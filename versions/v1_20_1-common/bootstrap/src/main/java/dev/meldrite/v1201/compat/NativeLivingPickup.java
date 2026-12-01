package dev.meldrite.v1201.compat;

import dev.meldrite.v1201.hook.ItemEntityPaperAccessMixin;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerAttemptPickupItemEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;

/** Coordinates events at native pickup decisions, before inventory or equipment changes. */
public final class NativeLivingPickup {
    private static final ThreadLocal<Pickup> PICKUPS = new ThreadLocal<>();

    private NativeLivingPickup() { }

    public static boolean get(LivingEntity entity) {
        if (entity instanceof Mob mob) return mob.canPickUpLoot();
        Boolean override = state(entity).meldrite$getPickupOverride();
        return override == null ? entity instanceof Player : override;
    }

    public static void set(LivingEntity entity, boolean pickup) {
        NativeEntityExtensions.requireThread(entity);
        if (entity instanceof Mob mob) mob.setCanPickUpLoot(pickup);
        else state(entity).meldrite$setPickupOverride(pickup);
    }

    /** The scope covers native notifications and drop callbacks as well as pickup events. */
    public static void pickup(LivingEntity entity, ItemEntity item, Runnable nativePickup) {
        if (entity.level().isClientSide) {
            nativePickup.run();
            return;
        }
        NativeEntityExtensions.requireThread(entity);
        Pickup previous = PICKUPS.get();
        for (Pickup active = previous; active != null; active = active.parent) {
            if (active.item != item) continue;
            // Raider and Pillager delegate to their superclass through a wrapped native call.
            if (active == previous && active.entity == entity && active.delegating) {
                active.delegating = false;
                nativePickup.run();
            }
            return;
        }
        if (entity instanceof Mob && !canMobPickup(item)) return;
        PICKUPS.set(new Pickup(previous, entity, item));
        try {
            nativePickup.run();
        } finally {
            if (previous == null) PICKUPS.remove();
            else PICKUPS.set(previous);
        }
    }

    public static void delegate(Mob entity, ItemEntity item, Runnable nativePickup) {
        Pickup pickup = requirePickup(entity, item);
        pickup.delegating = true;
        try {
            nativePickup.run();
        } finally {
            pickup.delegating = false;
        }
    }

    /** Called after the native count read and, on Forge, after its pickup hook accepted. */
    @SuppressWarnings("deprecation")
    public static boolean playerPickup(Player player, ItemEntity item, ItemStack stack) {
        if (!(player instanceof ServerPlayer)) return true;
        var access = itemAccess(item);
        UUID owner = access.meldrite$getOwner();
        if (access.meldrite$getPickupDelay() != 0 || owner != null && !owner.equals(player.getUUID())) return true;

        Pickup pickup = requirePickup(player, item);
        pickup.playerStack = stack;
        pickup.playerCount = stack.getCount();
        // A Forge hook can already have handled the item. Preserve its native completion path.
        if (item.isRemoved() || item.getItem() != stack || stack.isEmpty()) return true;
        if (!NativeEntityExtensions.eventsAvailable() || !playerListeners()) return get(player);

        Inventory inventory = player.getInventory();
        int count = stack.getCount();
        int canHold = playerCapacity(inventory, stack);
        int remaining = count - canHold;
        var bukkitPlayer = (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player);
        var bukkitItem = (org.bukkit.entity.Item) NativeEntityExtensions.bukkit(item);
        var beforeAttempt = new Snapshot(player, item, inventory);
        var attempt = new PlayerAttemptPickupItemEvent(bukkitPlayer, bukkitItem, remaining);
        Bukkit.getPluginManager().callEvent(attempt);
        pickup.flyAtPlayer = attempt.getFlyAtPlayer();
        if (!beforeAttempt.unchanged()) return false;
        if (attempt.isCancelled()) {
            cancelledAnimation(player, item, count, pickup.flyAtPlayer);
            return false;
        }
        if (canHold == 0) return get(player);

        // CraftBukkit exposes the transferable quantity during both pickup events.
        stack.setCount(canHold);
        try {
            var beforePickup = new Snapshot(player, item, inventory);
            var legacy = new PlayerPickupItemEvent(bukkitPlayer, bukkitItem, remaining);
            legacy.setCancelled(!get(player));
            Bukkit.getPluginManager().callEvent(legacy);
            pickup.flyAtPlayer = legacy.getFlyAtPlayer();
            if (!beforePickup.unchanged()) return false;
            if (legacy.isCancelled()) {
                cancelledAnimation(player, item, count, pickup.flyAtPlayer);
                return false;
            }

            var event = new EntityPickupItemEvent(bukkitPlayer, bukkitItem, remaining);
            event.setCancelled(!get(player));
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled() && beforePickup.unchanged();
        } finally {
            // Restore our temporary quantity while retaining listener metadata and explicit count edits.
            if (item.getItem() == stack && stack.getCount() == canHold) stack.setCount(count);
        }
    }

    public static void playerInventoryAdded(Player player, ItemEntity item, ItemStack stack) {
        if (!(player instanceof ServerPlayer)) return;
        Pickup pickup = requirePickup(player, item);
        if (pickup.playerStack == stack) {
            pickup.pickedUp = Math.max(0, pickup.playerCount - stack.getCount());
        }
    }

    public static int playerPickupCount(Player player, ItemEntity item, int nativeCount) {
        if (!(player instanceof ServerPlayer)) return nativeCount;
        Pickup pickup = requirePickup(player, item);
        return pickup.pickedUp < 0 ? nativeCount : pickup.pickedUp;
    }

    public static boolean flyAtPlayer(Player player, ItemEntity item) {
        return !(player instanceof ServerPlayer) || requirePickup(player, item).flyAtPlayer;
    }

    /** Only the ground-item equip call participates. Other uses retain native decisions. */
    public static boolean equipment(Mob entity, ItemStack stack, EquipmentSlot slot, boolean nativeAllowed) {
        Pickup pickup = PICKUPS.get();
        if (pickup == null || pickup.entity != entity || pickup.dispatched
                || !ItemStack.matches(stack, pickup.item.getItem())) return nativeAllowed;
        int remaining = slot.isArmor() ? Math.max(0, stack.getCount() - 1) : 0;
        return mobPickup(entity, pickup.item, remaining, nativeAllowed, null);
    }

    public static boolean inventoryPickup(Mob entity, ItemEntity item, SimpleContainer inventory) {
        return mobPickup(entity, item, inventoryRemaining(inventory, item.getItem()), true, inventory);
    }

    public static boolean inventoryEligibility(Mob entity, ItemStack stack, boolean nativeAllowed) {
        Pickup pickup = PICKUPS.get();
        if (pickup != null && pickup.entity == entity && !pickup.dispatched && pickup.item.getItem() == stack) {
            pickup.inventoryEligible = nativeAllowed;
        }
        return nativeAllowed;
    }

    /** The carrier checks capacity again after wantsToPickUp has completed all native predicates. */
    public static boolean inventoryCapacity(SimpleContainer inventory, ItemStack stack, boolean nativeAllowed) {
        Pickup pickup = PICKUPS.get();
        if (!nativeAllowed || pickup == null || !pickup.inventoryEligible || pickup.dispatched
                || pickup.item.getItem() != stack || !(pickup.entity instanceof Mob mob)
                || !(mob instanceof InventoryCarrier carrier) || carrier.getInventory() != inventory) return nativeAllowed;
        pickup.inventoryEligible = false;
        return inventoryPickup(mob, pickup.item, inventory);
    }

    public static boolean mobPickup(Mob entity, ItemEntity item, int remaining, boolean nativeAllowed,
            Container inventory) {
        Pickup pickup = requirePickup(entity, item);
        pickup.dispatched = true;
        if (!canMobPickup(item) || item.isRemoved() || item.getItem().isEmpty()) return false;
        if (!NativeEntityExtensions.eventsAvailable()
                || EntityPickupItemEvent.getHandlerList().getRegisteredListeners().length == 0) return nativeAllowed;

        var before = new Snapshot(entity, item, inventory);
        var event = new EntityPickupItemEvent(
                (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(entity),
                (org.bukkit.entity.Item) NativeEntityExtensions.bukkit(item), remaining);
        event.setCancelled(!nativeAllowed);
        Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled() && before.unchanged();
    }

    private static boolean playerListeners() {
        return PlayerAttemptPickupItemEvent.getHandlerList().getRegisteredListeners().length != 0
                || PlayerPickupItemEvent.getHandlerList().getRegisteredListeners().length != 0
                || EntityPickupItemEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    private static void cancelledAnimation(Player player, ItemEntity item, int count, boolean fly) {
        if (fly) player.take(item, count);
    }

    /** Mirrors Inventory.add's usable slots without invoking a mutating add on a fake player. */
    private static int playerCapacity(Inventory inventory, ItemStack stack) {
        int count = stack.getCount();
        if (inventory.player.getAbilities().instabuild) return count;
        if (stack.isDamaged()) return inventory.getFreeSlot() < 0 ? 0 : count;
        int remaining = count;
        for (ItemStack present : inventory.items) {
            int space = present.isEmpty() ? Math.min(stack.getMaxStackSize(), inventory.getMaxStackSize())
                    : mergeSpace(inventory, present, stack);
            remaining -= Math.min(remaining, Math.max(0, space));
            if (remaining == 0) return count;
        }
        remaining -= Math.min(remaining, mergeSpace(inventory, inventory.getItem(40), stack));
        return count - remaining;
    }

    private static int mergeSpace(Inventory inventory, ItemStack present, ItemStack stack) {
        if (present.isEmpty() || !present.isStackable() || !ItemStack.isSameItemSameTags(present, stack)) return 0;
        return Math.max(0, Math.min(present.getMaxStackSize(), inventory.getMaxStackSize()) - present.getCount());
    }

    /** SimpleContainer merges occupied slots, then moves its entire remainder to one empty slot. */
    private static int inventoryRemaining(SimpleContainer inventory, ItemStack stack) {
        int remaining = stack.getCount();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack present = inventory.getItem(slot);
            if (present.isEmpty()) return 0;
            if (ItemStack.isSameItemSameTags(present, stack)) {
                int space = Math.min(inventory.getMaxStackSize(), present.getMaxStackSize()) - present.getCount();
                remaining -= Math.min(remaining, Math.max(0, space));
            }
        }
        return remaining;
    }

    private static boolean canMobPickup(ItemEntity item) {
        if (!(item instanceof PaperItemAccess access)) throw new IllegalStateException("ITEM_EXTENSION_MIXIN_MISSING");
        return access.meldrite$canMobPickup();
    }

    private static ItemEntityPaperAccessMixin itemAccess(ItemEntity item) {
        return (ItemEntityPaperAccessMixin) (Object) item;
    }

    private static Pickup requirePickup(LivingEntity entity, ItemEntity item) {
        Pickup pickup = PICKUPS.get();
        if (pickup == null || pickup.entity != entity || pickup.item != item) {
            throw new IllegalStateException("LIVING_PICKUP_SCOPE_MISSING");
        }
        return pickup;
    }

    private static final class Pickup {
        private final Pickup parent;
        private final LivingEntity entity;
        private final ItemEntity item;
        private boolean delegating;
        private boolean dispatched;
        private boolean inventoryEligible;
        private boolean flyAtPlayer = true;
        private ItemStack playerStack;
        private int playerCount;
        private int pickedUp = -1;

        private Pickup(Pickup parent, LivingEntity entity, ItemEntity item) {
            this.parent = parent;
            this.entity = entity;
            this.item = item;
        }
    }

    /** Listener edits invalidate the pending native locals and are retained for the next attempt. */
    private static final class Snapshot {
        private final LivingEntity entity;
        private final ItemEntity item;
        private final Level level;
        private final Vec3 entityPosition;
        private final Vec3 itemPosition;
        private final ItemStack reference;
        private final ItemStack stack;
        private final int delay;
        private final UUID owner;
        private final boolean pickupAllowed;
        private final boolean mobPickupAllowed;
        private final ItemStack[] equipment;
        private final ItemStack[] equipmentCopies;
        private final Container inventory;
        private final ItemStack[] contents;
        private final ItemStack[] contentCopies;
        private final int maxStackSize;
        private final int selected;
        private final boolean creative;

        private Snapshot(LivingEntity entity, ItemEntity item, Container inventory) {
            this.entity = entity;
            this.item = item;
            this.level = entity.level();
            this.entityPosition = entity.position();
            this.itemPosition = item.position();
            this.reference = item.getItem();
            this.stack = reference.copy();
            this.delay = itemAccess(item).meldrite$getPickupDelay();
            this.owner = itemAccess(item).meldrite$getOwner();
            this.pickupAllowed = get(entity);
            this.mobPickupAllowed = canMobPickup(item);
            EquipmentSlot[] slots = EquipmentSlot.values();
            this.equipment = new ItemStack[slots.length];
            this.equipmentCopies = new ItemStack[slots.length];
            for (int index = 0; index < slots.length; index++) {
                equipment[index] = entity.getItemBySlot(slots[index]);
                equipmentCopies[index] = equipment[index].copy();
            }
            this.inventory = inventory;
            int size = inventory == null ? 0 : inventory.getContainerSize();
            this.contents = new ItemStack[size];
            this.contentCopies = new ItemStack[size];
            for (int slot = 0; slot < size; slot++) {
                contents[slot] = inventory.getItem(slot);
                contentCopies[slot] = contents[slot].copy();
            }
            this.maxStackSize = inventory == null ? 0 : inventory.getMaxStackSize();
            this.selected = entity instanceof Player player ? player.getInventory().selected : -1;
            this.creative = entity instanceof Player player && player.getAbilities().instabuild;
        }

        private boolean unchanged() {
            if (entity.isRemoved() || !entity.isAlive() || item.isRemoved()
                    || entity.level() != level || item.level() != level
                    || !entityPosition.equals(entity.position()) || !itemPosition.equals(item.position())
                    || item.getItem() != reference || !ItemStack.matches(reference, stack)
                    || itemAccess(item).meldrite$getPickupDelay() != delay
                    || !java.util.Objects.equals(itemAccess(item).meldrite$getOwner(), owner)
                    || get(entity) != pickupAllowed || canMobPickup(item) != mobPickupAllowed) return false;
            if (entity instanceof Player player && (player.getInventory() != inventory
                    || player.getInventory().selected != selected || player.getAbilities().instabuild != creative)) return false;
            if (inventory != null && entity instanceof InventoryCarrier carrier && carrier.getInventory() != inventory) return false;
            EquipmentSlot[] slots = EquipmentSlot.values();
            for (int index = 0; index < slots.length; index++) {
                if (entity.getItemBySlot(slots[index]) != equipment[index]
                        || !ItemStack.matches(equipment[index], equipmentCopies[index])) return false;
            }
            if (inventory == null) return true;
            if (inventory.getContainerSize() != contents.length || inventory.getMaxStackSize() != maxStackSize) return false;
            for (int slot = 0; slot < contents.length; slot++) {
                if (inventory.getItem(slot) != contents[slot] || !ItemStack.matches(contents[slot], contentCopies[slot])) return false;
            }
            return true;
        }
    }

    private static PaperLivingPickupAccess state(LivingEntity entity) {
        if (!(entity instanceof PaperLivingPickupAccess access)) throw new IllegalStateException("LIVING_PICKUP_MIXIN_MISSING");
        return access;
    }
}
