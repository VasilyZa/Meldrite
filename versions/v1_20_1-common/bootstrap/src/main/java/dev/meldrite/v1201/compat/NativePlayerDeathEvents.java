package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.hook.LivingEntityPlayerDeathAccessMixin;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;

/** Native loot runs once, with inventory removal deferred until PlayerDeathEvent accepts it. */
public final class NativePlayerDeathEvents {
    private static final ThreadLocal<Death> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<ServerPlayer> RECOVERING = new ThreadLocal<>();
    private static final String SAVED_RESULT = "MeldritePlayerDeath";
    private static final String SAVED_RECOVERY = "MeldritePlayerDeathRecovery";

    private NativePlayerDeathEvents() { }

    public static void die(ServerPlayer player, DamageSource source, Operation<Void> original) {
        if (active(player)) return;
        if (!NativeEntityExtensions.eventsAvailable() || player.isRemoved()) {
            original.call(source);
            return;
        }
        NativeEntityExtensions.requireThread(player);
        Result pending = access(player).meldrite$playerDeathResult();
        if (pending != null && !pending.complete) throw new IllegalStateException("PLAYER_DEATH_COMMIT_INCOMPLETE");
        if (pending != null && player.getHealth() <= 0) return;
        // A native revival between deaths starts a new decision, using the current inventory.
        access(player).meldrite$playerDeathResult(null);
        Death previous = CURRENT.get();
        CURRENT.set(new Death(player, previous));
        Throwable failure = null;
        try {
            NativeDeathEvents.die(player, source, original);
        } catch (RuntimeException | Error error) {
            failure = error;
            throw error;
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
            try {
                recoverMenuItems(player);
            } catch (RuntimeException | Error recoveryFailure) {
                if (failure == null) throw recoveryFailure;
                failure.addSuppressed(recoveryFailure);
            }
        }
    }

    public static boolean active(LivingEntity player) {
        return find(player) != null;
    }

    /** This anchor follows Forge onLivingDeath and precedes death messages and native cleanup. */
    public static boolean prepare(ServerPlayer player, DamageSource source) {
        Death death = find(player);
        if (death == null) return true;
        if (death.prepareStarted) throw new IllegalStateException("PLAYER_DEATH_PREPARED_TWICE");
        death.prepareStarted = true;
        if (player.isRemoved()) return false;
        PlayerState beforeClose = new PlayerState(player);
        death.spectator = player.isSpectator();
        death.keep = death.spectator || player.level().getGameRules().getBoolean(GameRules.RULE_KEEPINVENTORY);
        death.message = player.getCombatTracker().getDeathMessage();
        // Until inventory commits, an invalidated callback or an in-callback save must
        // hand the current native inventory and XP to the next player intact.
        Result preservation = new Result(true, true, 0, 0, 0);
        preservation.complete = true;
        access(player).meldrite$playerDeathResult(preservation);
        NativeDeathEvents.playerLoot(player, () -> {
            InventoryEventBridge.pushCloseReason(InventoryCloseEvent.Reason.DEATH);
            try {
                player.closeContainer();
            } finally {
                InventoryEventBridge.popCloseReason();
            }
            // A close listener may revive, teleport, disconnect, or open a new menu.
            if (!beforeClose.matchesPlayer(player) || player.containerMenu != player.inventoryMenu) return;
            death.state = new PlayerState(player);
            death.inventory = new InventoryState(player.getInventory());
            if (!death.spectator) {
                ((LivingEntityPlayerDeathAccessMixin) player).meldrite$generatePlayerDeathLoot(source);
            }
        });
        death.prepared = true;
        if (NativeDeathEvents.stopDeath(player)) return false;
        return death.state.matchesPlayer(player);
    }

    public static boolean prepared(ServerPlayer player) {
        Death death = find(player);
        return death != null && death.prepared;
    }

    public static boolean showMessage(ServerPlayer player, boolean nativeRule) {
        Death death = find(player);
        return nativeRule && (death == null || !death.prepared
                || death.message != null && !death.message.getString().isEmpty());
    }

    public static Component message(ServerPlayer player) {
        Death death = required(player);
        return death.message == null ? CommonComponents.EMPTY : death.message;
    }

    public static PlayerDeathEvent event(ServerPlayer player, List<org.bukkit.inventory.ItemStack> drops, int experience) {
        Death death = required(player);
        var event = new PlayerDeathEvent((CraftPlayer) NativeEntityExtensions.bukkit(player), drops,
                experience, 0, 0, 0, NativeChatMessage.component(death.message), null,
                !death.spectator && (!death.keep || experience > 0));
        event.setKeepInventory(death.keep);
        event.setKeepLevel(death.keep);
        return event;
    }

    public static boolean matches(LivingEntity entity) {
        if (!(entity instanceof ServerPlayer player)) return true;
        Death death = find(player);
        return death != null && death.state != null && death.inventory != null && death.state.matches(player)
                && death.inventory.matches();
    }

    /** All plugin stack/component conversions complete before the first inventory mutation. */
    public static void prepareCommit(ServerPlayer player, PlayerDeathEvent event) {
        Death death = required(player);
        Result result = new Result(event.getKeepInventory(), event.getKeepLevel(), event.getNewExp(),
                event.getNewLevel(), event.getNewTotalExp());
        result.validate();
        death.retained = result.keepInventory ? null : death.inventory.retained(event.getItemsToKeep());
        death.message = event.deathMessage() == null ? null : NativeChatMessage.text(event.deathMessage());
        death.result = result;
    }

    public static void commit(ServerPlayer player) {
        Death death = required(player);
        if (death.result == null || !matches(player)) throw new IllegalStateException("PLAYER_DEATH_COMMIT_STATE_CHANGED");
        // Keep an incomplete decision on failure so a retry cannot generate the same drops again.
        access(player).meldrite$playerDeathResult(death.result);
        if (death.retained != null) death.inventory.commit(death.retained);
    }

    /** Publication failures retain an incomplete result and quarantine owned menu stacks. */
    public static void complete(ServerPlayer player) {
        Death death = required(player);
        if (death.result == null || access(player).meldrite$playerDeathResult() != death.result) {
            throw new IllegalStateException("PLAYER_DEATH_RESULT_CHANGED_DURING_PUBLICATION");
        }
        access(player).meldrite$playerDeathRecovery().removeIf(death.menuItems::containsKey);
        death.result.complete = true;
    }

    public static boolean keepInventoryForLoot(Player player, boolean nativeRule) {
        Death death = find(player);
        // Resolve both final Bukkit decisions from the same native/Forge loot pass.
        return death == null || death.spectator || !NativeDeathEvents.collecting(player) ? nativeRule : false;
    }

    public static boolean retainInventoryDrop(ServerPlayer player, ItemEntity item, boolean keepInventory) {
        return keepInventory && required(player).inventoryDrops.containsKey(item);
    }

    public static boolean menuClosing(Player player) {
        Death death = find(player);
        return death != null && death.closingMenu != null;
    }

    public static void closeContainer(ServerPlayer player, Operation<Void> original) {
        Death death = find(player);
        if (death != null && death.closingMenu != null) return;
        original.call();
    }

    public static void doCloseContainer(ServerPlayer player, Operation<Void> original) {
        Death death = find(player);
        if (death == null || !NativeDeathEvents.collecting(player)) {
            original.call();
            return;
        }
        if (death.closingMenu != null) return;
        death.closingMenu = player.containerMenu;
        try {
            original.call();
        } finally {
            death.closingMenu = null;
        }
    }

    public static AbstractContainerMenu closingMenu(ServerPlayer player, AbstractContainerMenu current) {
        Death death = find(player);
        return death == null || death.closingMenu == null ? current : death.closingMenu;
    }

    public static boolean replaceClosedMenu(ServerPlayer player) {
        Death death = find(player);
        return death == null || death.closingMenu == null || player.containerMenu == death.closingMenu;
    }

    /** Ownership transfers only after native removal, before copies or Mod toss callbacks. */
    public static void ownMenuItem(Player player, ItemStack stack) {
        if (stack.isEmpty() || !menuClosing(player)) return;
        Death death = required((ServerPlayer) player);
        if (death.menuItems.put(stack, Boolean.TRUE) == null) {
            access(death.player).meldrite$playerDeathRecovery().add(stack);
        }
    }

    public static void recoverMenuItems(ServerPlayer player) {
        List<ItemStack> items = access(player).meldrite$playerDeathRecovery();
        Result result = access(player).meldrite$playerDeathResult();
        if (items.isEmpty() || active(player) || player.isRemoved() || RECOVERING.get() == player
                || result != null && !result.complete) return;
        NativeEntityExtensions.requireThread(player);
        ServerPlayer previous = RECOVERING.get();
        RECOVERING.set(player);
        try {
            Inventory inventory = player.getInventory();
            for (var iterator = items.iterator(); iterator.hasNext();) {
                ItemStack stack = iterator.next();
                if (stack.isEmpty()) {
                    iterator.remove();
                    continue;
                }
                // Reserve a whole-stack fit before native add, including creative players.
                // A full creative inventory otherwise consumes the remainder in Inventory.add.
                int maximum = Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize());
                boolean damaged = stack.isDamaged();
                for (int slot = 0; slot < inventory.items.size(); slot++) {
                    ItemStack current = inventory.getItem(slot);
                    boolean compatible = current.isEmpty()
                            || !damaged && ItemStack.isSameItemSameTags(current, stack);
                    if (!compatible || stack.getCount() > maximum - current.getCount()) continue;
                    inventory.add(slot, stack);
                    if (!stack.isEmpty()) throw new IllegalStateException("PLAYER_DEATH_MENU_RECOVERY_REJECTED");
                    break;
                }
                if (stack.isEmpty()) iterator.remove();
            }
            inventory.setChanged();
        } finally {
            if (previous == null) RECOVERING.remove();
            else RECOVERING.set(previous);
        }
    }

    public static ItemStack vanishing(Inventory inventory, int slot, Operation<ItemStack> original) {
        Death death = collecting(inventory);
        if (death == null) return original.call(inventory, slot);
        death.inventory.requireIdle();
        death.inventory.requireMatches();
        death.inventory.remove(slot, () -> original.call(inventory, slot));
        return death.inventory.originals[slot];
    }

    public static void dropAll(Inventory inventory, Operation<Void> original) {
        Death death = collecting(inventory);
        if (death == null) {
            original.call();
            return;
        }
        death.inventory.dropAll(original);
    }

    public static ItemStack dropStack(Inventory inventory, List<?> list, int index, ItemStack nativeStack) {
        Death death = collecting(inventory);
        if (death == null) return nativeStack;
        InventoryState state = death.inventory;
        state.requireDropPass();
        state.requireMatches();
        int slot = state.slot(list, index);
        if (state.pendingSlot != -1 || nativeStack != state.originals[slot]) {
            throw new IllegalStateException("PLAYER_DEATH_INVENTORY_DROP_SOURCE_CHANGED");
        }
        if (state.removed[slot]) return ItemStack.EMPTY;
        if (!nativeStack.isEmpty()) state.pendingSlot = slot;
        return nativeStack;
    }

    public static ItemEntity drop(Inventory inventory, Player player, ItemStack stack,
                                  boolean random, boolean trace, Operation<ItemEntity> original) {
        // Native Player.drop and Mod hooks receive a full native copy, including platform data.
        // Its detached entity must not share the still-owned inventory stack with LivingDrops.
        Death death = collecting(inventory);
        if (death == null) return original.call(player, stack, random, trace);
        InventoryState state = death.inventory;
        state.requireDropPass();
        state.requireMatches();
        if (player != inventory.player || state.pendingSlot < 0 || state.pendingDropped
                || stack != state.originals[state.pendingSlot]) {
            throw new IllegalStateException("PLAYER_DEATH_INVENTORY_DROP_SOURCE_CHANGED");
        }
        state.dropInProgress = true;
        try {
            ItemStack detached = stack.copy();
            if (detached == stack || !ItemStack.matches(state.snapshots[state.pendingSlot], detached)) {
                throw new IllegalStateException("PLAYER_DEATH_INVENTORY_DROP_COPY_REJECTED");
            }
            state.requireMatches();
            ItemEntity item = original.call(player, detached, random, trace);
            state.requireMatches();
            if (item != null) death.inventoryDrops.put(item, Boolean.TRUE);
            state.pendingDropped = true;
            return item;
        } finally {
            state.dropInProgress = false;
        }
    }

    public static Object clearDropSlot(Inventory inventory, List<?> list, int index, Object value,
                                       Operation<Object> original) {
        Death death = collecting(inventory);
        if (death == null) return original.call(list, index, value);
        if (value != ItemStack.EMPTY) throw new IllegalStateException("PLAYER_DEATH_UNEXPECTED_INVENTORY_WRITE");
        InventoryState state = death.inventory;
        state.requireDropPass();
        state.requireMatches();
        int slot = state.slot(list, index);
        if (state.pendingSlot != slot || !state.pendingDropped) {
            throw new IllegalStateException("PLAYER_DEATH_INVENTORY_DROP_SOURCE_CHANGED");
        }
        state.remove(slot, () -> original.call(list, index, value));
        state.pendingSlot = -1;
        state.pendingDropped = false;
        return state.originals[slot];
    }

    public static void checkRespawn(ServerPlayer previous) {
        if (active(previous)) throw new IllegalStateException("PLAYER_RESPAWN_DURING_DEATH_CALLBACK");
        Result result = access(previous).meldrite$playerDeathResult();
        if (result != null && !result.complete) throw new IllegalStateException("PLAYER_DEATH_COMMIT_INCOMPLETE");
    }

    /** The remaining native inventory contains keepInventory/itemsToKeep and later Mod edits. */
    public static boolean copyInventory(ServerPlayer previous, boolean alive, boolean nativeRule) {
        return nativeRule || !alive && access(previous).meldrite$playerDeathResult() != null;
    }

    public static int copiedScore(ServerPlayer previous, boolean alive, int nativeScore, int replacementScore) {
        Result result = access(previous).meldrite$playerDeathResult();
        return !alive && result != null && !result.keepInventory && !previous.isSpectator()
                ? replacementScore : nativeScore;
    }

    /** Called after native inventory/XP copies and before Forge's original PlayerEvent.Clone. */
    public static void restore(ServerPlayer replacement, ServerPlayer previous, boolean alive) {
        checkRespawn(previous);
        List<ItemStack> recovery = access(previous).meldrite$playerDeathRecovery();
        List<ItemStack> current = access(replacement).meldrite$playerDeathRecovery();
        if (current != recovery && !current.isEmpty()) {
            throw new IllegalStateException("PLAYER_DEATH_RECOVERY_OWNER_CHANGED");
        }
        // Share the holder until respawn publication succeeds, including Clone failure/retry.
        access(replacement).meldrite$playerDeathRecovery(recovery);
        Result result = access(previous).meldrite$playerDeathResult();
        if (alive || result == null) return;
        result.validate();
        if (result.keepLevel) {
            replacement.experienceLevel = previous.experienceLevel;
            replacement.totalExperience = previous.totalExperience;
            replacement.experienceProgress = previous.experienceProgress;
        } else {
            replacement.experienceLevel = result.newLevel;
            replacement.totalExperience = result.newTotal;
            replacement.experienceProgress = 0;
            replacement.giveExperiencePoints(result.newExperience);
        }
    }

    public static void respawned(ServerPlayer previous, boolean alive) {
        if (!alive) access(previous).meldrite$playerDeathResult(null);
        access(previous).meldrite$playerDeathRecovery(new ArrayList<>());
    }

    /** Pending decisions survive a dead player's save/disconnect until native respawn. */
    public static void save(ServerPlayer player, CompoundTag tag) {
        Result result = access(player).meldrite$playerDeathResult();
        if (result != null && !result.complete) throw new IllegalStateException("PLAYER_DEATH_SAVE_DURING_COMMIT");
        if (menuClosing(player)) throw new IllegalStateException("PLAYER_DEATH_SAVE_DURING_MENU_CLOSE");
        var recovery = new ListTag();
        for (ItemStack stack : access(player).meldrite$playerDeathRecovery()) {
            if (!stack.isEmpty()) recovery.add(stack.save(new CompoundTag()));
        }
        if (recovery.isEmpty()) tag.remove(SAVED_RECOVERY);
        else tag.put(SAVED_RECOVERY, recovery);
        if (result == null || player.getHealth() > 0) {
            tag.remove(SAVED_RESULT);
            return;
        }
        var saved = new CompoundTag();
        saved.putInt("Version", 1);
        saved.putBoolean("KeepInventory", result.keepInventory);
        saved.putBoolean("KeepLevel", result.keepLevel);
        saved.putInt("NewExp", result.newExperience);
        saved.putInt("NewLevel", result.newLevel);
        saved.putInt("NewTotalExp", result.newTotal);
        tag.put(SAVED_RESULT, saved);
    }

    public static void load(ServerPlayer player, CompoundTag tag) {
        access(player).meldrite$playerDeathResult(null);
        var recovery = new ArrayList<ItemStack>();
        if (tag.contains(SAVED_RECOVERY)) {
            if (!tag.contains(SAVED_RECOVERY, 9)) throw new IllegalArgumentException("INVALID_PLAYER_DEATH_RECOVERY");
            ListTag savedItems = (ListTag) tag.get(SAVED_RECOVERY);
            if (!savedItems.isEmpty() && savedItems.getElementType() != 10) {
                throw new IllegalArgumentException("INVALID_PLAYER_DEATH_RECOVERY");
            }
            for (int index = 0; index < savedItems.size(); index++) {
                ItemStack stack = NativeItemBridge.readNativeStack(savedItems.getCompound(index));
                if (stack.isEmpty()) throw new IllegalArgumentException("INVALID_PLAYER_DEATH_RECOVERY_ITEM");
                recovery.add(stack);
            }
        }
        access(player).meldrite$playerDeathRecovery(recovery);
        if (player.getHealth() > 0 || !tag.contains(SAVED_RESULT)) return;
        if (!tag.contains(SAVED_RESULT, 10)) throw new IllegalArgumentException("INVALID_PLAYER_DEATH_STATE");
        CompoundTag saved = tag.getCompound(SAVED_RESULT);
        if (saved.getInt("Version") != 1) throw new IllegalArgumentException("UNSUPPORTED_PLAYER_DEATH_STATE_VERSION");
        if (!saved.contains("KeepInventory", 1) || !saved.contains("KeepLevel", 1)
                || !saved.contains("NewExp", 3) || !saved.contains("NewLevel", 3) || !saved.contains("NewTotalExp", 3)) {
            throw new IllegalArgumentException("INVALID_PLAYER_DEATH_STATE");
        }
        var result = new Result(saved.getBoolean("KeepInventory"), saved.getBoolean("KeepLevel"),
                saved.getInt("NewExp"), saved.getInt("NewLevel"), saved.getInt("NewTotalExp"));
        result.validate();
        result.complete = true;
        access(player).meldrite$playerDeathResult(result);
    }

    private static NativePlayerDeathAccess access(ServerPlayer player) {
        if (!(player instanceof NativePlayerDeathAccess access)) {
            throw new IllegalStateException("PLAYER_DEATH_ACCESS_MIXIN_MISSING");
        }
        return access;
    }

    private static Death collecting(Inventory inventory) {
        Death death = find(inventory.player);
        if (death == null) return null;
        if (death.inventory == null || death.inventory.inventory != inventory
                || !NativeDeathEvents.collecting(death.player)) {
            throw new IllegalStateException("PLAYER_DEATH_INVENTORY_REENTRY");
        }
        return death;
    }

    private static Death required(ServerPlayer player) {
        Death death = find(player);
        if (death == null) throw new IllegalStateException("PLAYER_DEATH_SCOPE_MISSING");
        return death;
    }

    private static Death find(LivingEntity entity) {
        for (Death death = CURRENT.get(); death != null; death = death.previous) {
            if (death.player == entity) return death;
        }
        return null;
    }

    public static final class Result {
        final boolean keepInventory;
        final boolean keepLevel;
        final int newExperience;
        final int newLevel;
        final int newTotal;
        boolean complete;

        private Result(boolean keepInventory, boolean keepLevel, int newExperience, int newLevel, int newTotal) {
            this.keepInventory = keepInventory;
            this.keepLevel = keepLevel;
            this.newExperience = newExperience;
            this.newLevel = newLevel;
            this.newTotal = newTotal;
        }

        private void validate() {
            if (!keepLevel && (newExperience < 0 || newLevel < 0 || newTotal < 0)) {
                throw new IllegalArgumentException("INVALID_PLAYER_DEATH_EXPERIENCE");
            }
        }
    }

    private static final class Death {
        final ServerPlayer player;
        final Death previous;
        final IdentityHashMap<ItemEntity, Boolean> inventoryDrops = new IdentityHashMap<>();
        final IdentityHashMap<ItemStack, Boolean> menuItems = new IdentityHashMap<>();
        PlayerState state;
        InventoryState inventory;
        AbstractContainerMenu closingMenu;
        Component message;
        ItemStack[] retained;
        Result result;
        boolean keep;
        boolean spectator;
        boolean prepareStarted;
        boolean prepared;

        Death(ServerPlayer player, Death previous) {
            this.player = player;
            this.previous = previous;
        }
    }

    private static final class PlayerState {
        final ServerLevel world;
        final UUID uuid;
        final Vec3 position;
        final ServerGamePacketListenerImpl connection;
        final GameType gameMode;
        final float health;
        final int level;
        final int total;
        final float progress;
        final MenuState menu;
        final MenuState inventoryMenu;

        PlayerState(ServerPlayer player) {
            world = player.serverLevel();
            uuid = player.getUUID();
            position = player.position();
            connection = player.connection;
            gameMode = player.gameMode.getGameModeForPlayer();
            health = player.getHealth();
            level = player.experienceLevel;
            total = player.totalExperience;
            progress = player.experienceProgress;
            menu = new MenuState(player.containerMenu, player.getInventory());
            inventoryMenu = player.containerMenu == player.inventoryMenu
                    ? menu : new MenuState(player.inventoryMenu, player.getInventory());
        }

        boolean matches(ServerPlayer player) {
            return matchesPlayer(player) && player.containerMenu == menu.menu
                    && player.inventoryMenu == inventoryMenu.menu && menu.matches() && inventoryMenu.matches();
        }

        boolean matchesPlayer(ServerPlayer player) {
            return !player.isRemoved() && player.serverLevel() == world && uuid.equals(player.getUUID())
                    && position.equals(player.position()) && player.connection == connection
                    && (connection == null || connection.player == player && connection.isAcceptingMessages())
                    && player.gameMode.getGameModeForPlayer() == gameMode && Float.compare(health, player.getHealth()) == 0
                    && level == player.experienceLevel && total == player.totalExperience
                    && Float.compare(progress, player.experienceProgress) == 0;
        }
    }

    private static final class MenuState {
        final AbstractContainerMenu menu;
        final ItemStack carried;
        final ItemStack carriedSnapshot;
        final ItemStack[] originals;
        final ItemStack[] snapshots;

        MenuState(AbstractContainerMenu menu, Inventory inventory) {
            this.menu = menu;
            carried = menu.getCarried();
            carriedSnapshot = carried.copy();
            originals = new ItemStack[menu.slots.size()];
            snapshots = new ItemStack[originals.length];
            for (int index = 0; index < originals.length; index++) {
                var slot = menu.slots.get(index);
                if (slot.container == inventory) continue;
                originals[index] = slot.getItem();
                snapshots[index] = originals[index].copy();
            }
        }

        boolean matches() {
            if (menu.slots.size() != originals.length || menu.getCarried() != carried
                    || !ItemStack.matches(carriedSnapshot, menu.getCarried())) return false;
            for (int index = 0; index < originals.length; index++) {
                if (originals[index] == null) continue;
                ItemStack current = menu.slots.get(index).getItem();
                if (current != originals[index] || !ItemStack.matches(snapshots[index], current)) return false;
            }
            return true;
        }
    }

    private static final class InventoryState {
        final Inventory inventory;
        final List<NonNullList<ItemStack>> compartments;
        final List<NonNullList<ItemStack>> layout;
        final int[] lengths;
        final IdentityHashMap<List<?>, Integer> offsets = new IdentityHashMap<>();
        final NonNullList<ItemStack> items;
        final NonNullList<ItemStack> armor;
        final NonNullList<ItemStack> offhand;
        final ItemStack[] originals;
        final ItemStack[] snapshots;
        final Runnable[] removals;
        final boolean[] removed;
        final int containerSize;
        final int mainOffset;
        final int mainSize;
        final int selected;
        int pendingSlot = -1;
        boolean pendingDropped;
        boolean dropInProgress;
        boolean dropStarted;
        boolean dropping;
        boolean dropped;
        boolean validating;
        boolean commitStarted;
        boolean committing;
        boolean committed;

        InventoryState(Inventory inventory) {
            this.inventory = inventory;
            if (!(inventory instanceof NativePlayerDeathInventoryAccess access)) {
                throw new IllegalStateException("PLAYER_DEATH_INVENTORY_ACCESS_MIXIN_MISSING");
            }
            items = inventory.items;
            armor = inventory.armor;
            offhand = inventory.offhand;
            selected = inventory.selected;
            compartments = access.meldrite$playerDeathCompartments();
            if (compartments == null) {
                throw new UnsupportedOperationException("PLAYER_DEATH_CUSTOM_INVENTORY_LAYOUT_UNSUPPORTED");
            }
            layout = new ArrayList<>(compartments);
            lengths = new int[layout.size()];
            int size = 0;
            for (int group = 0; group < layout.size(); group++) {
                NonNullList<ItemStack> list = layout.get(group);
                if (list == null || offsets.put(list, size) != null) {
                    throw new UnsupportedOperationException("PLAYER_DEATH_CUSTOM_INVENTORY_LAYOUT_UNSUPPORTED");
                }
                lengths[group] = list.size();
                size = Math.addExact(size, lengths[group]);
            }
            if (!offsets.containsKey(items) || !offsets.containsKey(armor) || !offsets.containsKey(offhand)) {
                throw new UnsupportedOperationException("PLAYER_DEATH_CUSTOM_INVENTORY_LAYOUT_UNSUPPORTED");
            }
            mainOffset = offsets.get(items);
            mainSize = items.size();
            // Vanilla still reports only the three base lists when a Mod appends compartments.
            // dropAll and getItem traverse the complete ordered native layout independently.
            containerSize = inventory.getContainerSize();
            if (containerSize < 0 || containerSize > size) {
                throw new UnsupportedOperationException("PLAYER_DEATH_CUSTOM_INVENTORY_LAYOUT_UNSUPPORTED");
            }
            originals = new ItemStack[size];
            snapshots = new ItemStack[size];
            removals = new Runnable[size];
            removed = new boolean[size];
            var identities = new IdentityHashMap<ItemStack, Boolean>();
            int slot = 0;
            for (int group = 0; group < layout.size(); group++) {
                NonNullList<ItemStack> list = layout.get(group);
                for (int index = 0; index < lengths[group]; index++, slot++) {
                    ItemStack stack = list.get(index);
                    if (stack == null || inventory.getItem(slot) != stack) {
                        throw new UnsupportedOperationException("PLAYER_DEATH_CUSTOM_INVENTORY_SLOT_MAPPING_UNSUPPORTED");
                    }
                    if (!stack.isEmpty() && identities.put(stack, Boolean.TRUE) != null) {
                        throw new UnsupportedOperationException("PLAYER_DEATH_ALIASED_INVENTORY_STACK_UNSUPPORTED");
                    }
                    originals[slot] = stack;
                }
            }
            for (slot = 0; slot < size; slot++) {
                snapshots[slot] = originals[slot].copy();
                if (!originals[slot].isEmpty() && snapshots[slot] == originals[slot]) {
                    throw new UnsupportedOperationException("PLAYER_DEATH_INVENTORY_STACK_COPY_UNSUPPORTED");
                }
            }
            if (!matches()) {
                throw new IllegalStateException("PLAYER_DEATH_INVENTORY_CHANGED_DURING_CAPTURE");
            }
        }

        int slot(List<?> list, int index) {
            Integer offset = offsets.get(list);
            if (offset == null) {
                throw new UnsupportedOperationException("PLAYER_DEATH_CUSTOM_INVENTORY_COMPARTMENT_UNSUPPORTED");
            }
            if (index < 0 || index >= list.size()) throw new IndexOutOfBoundsException(index);
            return offset + index;
        }

        void remove(int slot, Runnable operation) {
            if (slot < 0 || slot >= removed.length) throw new IndexOutOfBoundsException(slot);
            if (removed[slot]) throw new IllegalStateException("PLAYER_DEATH_INVENTORY_SLOT_REMOVED_TWICE");
            removed[slot] = true;
            removals[slot] = operation;
        }

        void requireIdle() {
            if (dropStarted || validating || commitStarted) {
                throw new IllegalStateException("PLAYER_DEATH_INVENTORY_REENTRY");
            }
        }

        void requireDropPass() {
            if (!dropping || validating || committing || dropInProgress) {
                throw new IllegalStateException("PLAYER_DEATH_INVENTORY_DROP_REENTRY");
            }
        }

        void dropAll(Operation<Void> original) {
            requireIdle();
            requireMatches();
            dropStarted = true;
            dropping = true;
            try {
                original.call();
                if (pendingSlot != -1 || pendingDropped || dropInProgress) {
                    throw new IllegalStateException("PLAYER_DEATH_INVENTORY_DROP_INCOMPLETE");
                }
                requireMatches();
                dropped = true;
            } finally {
                dropping = false;
            }
        }

        boolean matchesLayout() {
            if (inventory.player.getInventory() != inventory
                    || ((NativePlayerDeathInventoryAccess) inventory).meldrite$playerDeathCompartments() != compartments
                    || inventory.items != items || inventory.armor != armor || inventory.offhand != offhand
                    || inventory.selected != selected || compartments.size() != layout.size()) return false;
            for (int group = 0; group < layout.size(); group++) {
                if (compartments.get(group) != layout.get(group)
                        || layout.get(group).size() != lengths[group]) return false;
            }
            return inventory.getContainerSize() == containerSize;
        }

        boolean matches() {
            if (validating) throw new IllegalStateException("PLAYER_DEATH_INVENTORY_VALIDATION_REENTRY");
            validating = true;
            try {
                if (dropStarted && !dropping && !dropped || commitStarted && !committing && !committed
                        || !matchesLayout()) return false;
                var identities = new IdentityHashMap<ItemStack, Boolean>();
                int slot = 0;
                for (int group = 0; group < layout.size(); group++) {
                    NonNullList<ItemStack> list = layout.get(group);
                    for (int index = 0; index < lengths[group]; index++, slot++) {
                        ItemStack current = list.get(index);
                        if (current != originals[slot] || inventory.getItem(slot) != current
                                || !ItemStack.matches(snapshots[slot], current)) return false;
                        if (!current.isEmpty() && identities.put(current, Boolean.TRUE) != null) return false;
                    }
                }
                return matchesLayout();
            } finally {
                validating = false;
            }
        }

        void requireMatches() {
            if (!matches()) throw new IllegalStateException("PLAYER_DEATH_INVENTORY_STATE_CHANGED");
        }

        ItemStack[] retained(List<org.bukkit.inventory.ItemStack> requests) {
            var remaining = new ArrayList<ItemStack>();
            for (org.bukkit.inventory.ItemStack request : requests) {
                if (request == null || request.getType().isAir() || request.getAmount() <= 0) continue;
                ItemStack stack = CraftItemStack.asNMSCopy(request);
                if (!stack.isEmpty()) remaining.add(stack);
            }
            ItemStack[] kept = new ItemStack[originals.length];
            for (int slot = 0; slot < kept.length; slot++) {
                ItemStack original = snapshots[slot];
                int amount = 0;
                for (ItemStack request : remaining) {
                    if (!request.isEmpty() && ItemStack.isSameItemSameTags(original, request)) {
                        int matched = Math.min(original.getCount() - amount, request.getCount());
                        amount += matched;
                        request.shrink(matched);
                    }
                }
                kept[slot] = amount == 0 ? ItemStack.EMPTY : original.copyWithCount(amount);
            }
            // Fit unmatched keep requests into the main inventory before the first mutation.
            for (ItemStack request : remaining) {
                for (int index = 0; index < mainSize && !request.isEmpty(); index++) {
                    int slot = mainOffset + index;
                    ItemStack stack = kept[slot];
                    if (!stack.isEmpty() && !ItemStack.isSameItemSameTags(stack, request)) continue;
                    int room = Math.min(request.getMaxStackSize(), inventory.getMaxStackSize()) - stack.getCount();
                    int amount = Math.min(Math.max(0, room), request.getCount());
                    if (amount == 0) continue;
                    kept[slot] = request.copyWithCount(stack.getCount() + amount);
                    request.shrink(amount);
                }
                if (!request.isEmpty()) throw new IllegalArgumentException("PLAYER_DEATH_KEEP_ITEMS_OVERFLOW");
            }
            return kept;
        }

        void commit(ItemStack[] kept) {
            if (commitStarted || dropping || validating || pendingSlot != -1) {
                throw new IllegalStateException("PLAYER_DEATH_INVENTORY_COMMIT_REENTRY");
            }
            requireMatches();
            commitStarted = true;
            committing = true;
            try {
                for (int slot = 0; slot < originals.length; slot++) {
                    requireMatches();
                    boolean unchanged = ItemStack.matches(snapshots[slot], kept[slot]);
                    requireMatches();
                    if (unchanged) continue;
                    if (removals[slot] != null) removals[slot].run();
                    else inventory.setItem(slot, ItemStack.EMPTY);
                    acceptSlot(slot, ItemStack.EMPTY, "PLAYER_DEATH_INVENTORY_REMOVAL_REJECTED");
                    if (!kept[slot].isEmpty()) {
                        inventory.setItem(slot, kept[slot]);
                        acceptSlot(slot, kept[slot], "PLAYER_DEATH_INVENTORY_KEEP_REJECTED");
                    }
                }
                inventory.setChanged();
                requireMatches();
                committed = true;
            } finally {
                committing = false;
            }
        }

        void acceptSlot(int slot, ItemStack expected, String rejection) {
            if (!matchesLayout()) throw new IllegalStateException("PLAYER_DEATH_INVENTORY_CHANGED_DURING_COMMIT");
            ItemStack current = inventory.getItem(slot);
            if (current == null || !ItemStack.matches(current, expected)) throw new IllegalStateException(rejection);
            ItemStack snapshot = current.copy();
            if (!ItemStack.matches(current, expected) || !ItemStack.matches(snapshot, expected)
                    || !current.isEmpty() && snapshot == current) throw new IllegalStateException(rejection);
            originals[slot] = current;
            snapshots[slot] = snapshot;
            requireMatches();
        }
    }
}
