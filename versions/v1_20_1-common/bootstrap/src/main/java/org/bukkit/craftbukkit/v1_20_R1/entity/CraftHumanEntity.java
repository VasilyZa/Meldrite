package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.HungerManagerPaperAccess;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.GameType;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventory;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryPlayer;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryView;

public class CraftHumanEntity extends CraftLivingEntity implements org.bukkit.entity.HumanEntity {
    private volatile Player nativePlayer;
    protected volatile org.bukkit.permissions.PermissibleBase perm;
    private boolean op;
    private final CraftInventoryPlayer inventory;
    private final CraftInventory enderChest;
    private AbstractContainerMenu openedInventoryHandler;
    private CraftInventoryView openedInventoryView;
    public CraftHumanEntity(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) {
        super(delegate, context, entities);
        // Do not call the overridable CraftPlayer#getHandle() while the
        // subclass is being constructed.  The entity bridge may still be
        // publishing this facade, so the player lookup is not yet guaranteed
        // to be visible through the facade cache.
        this.nativePlayer = (Player) entities.require(delegate.identity().handle());
        this.perm = new dev.meldrite.v1201.compat.NativePermissible(this,
                () -> nativePlayer instanceof ServerPlayer player ? player.createCommandSourceStack() : null);
        this.inventory = new CraftInventoryPlayer(nativePlayer.getInventory());
        this.enderChest = new CraftInventory(nativePlayer.getEnderChestInventory(), this, org.bukkit.event.inventory.InventoryType.ENDER_CHEST);
    }
    @Override public Player getHandle() { return (Player) super.getHandle(); }
    @Override public void meldrite$rebindNative(net.minecraft.world.entity.Entity replacement) {
        if (!(replacement instanceof Player next)) throw new IllegalArgumentException("HUMAN_REBIND_REQUIRES_PLAYER");
        super.meldrite$rebindNative(replacement);
        nativePlayer = next;
        inventory.meldrite$rebindInventory(next.getInventory());
        enderChest.meldrite$rebindInventory(next.getEnderChestInventory());
        openedInventoryHandler = null;
        openedInventoryView = null;
    }
    @Override public boolean isOp() {
        return nativePlayer instanceof ServerPlayer player ? player.server.getPlayerList().isOp(player.getGameProfile()) : op;
    }
    @Override public void setOp(boolean value) {
        requireWritable();
        if (isOp() == value) return;
        if (nativePlayer instanceof ServerPlayer player) {
            if (value) player.server.getPlayerList().op(player.getGameProfile());
            else player.server.getPlayerList().deop(player.getGameProfile());
        } else op = value;
        perm.recalculatePermissions();
    }
    @Override public boolean isPermissionSet(String name) { return perm.isPermissionSet(name); }
    @Override public boolean isPermissionSet(org.bukkit.permissions.Permission permission) { return perm.isPermissionSet(permission); }
    @Override public boolean hasPermission(String name) { return perm.hasPermission(name); }
    @Override public boolean hasPermission(org.bukkit.permissions.Permission permission) { return perm.hasPermission(permission); }
    public net.kyori.adventure.util.TriState meldrite$bukkitPermissionValue(String name) {
        var current = perm;
        if (current instanceof dev.meldrite.v1201.compat.NativePermissible nativePermissible) {
            return nativePermissible.bukkitValue(name);
        }
        if (!current.isPermissionSet(name) && getServer().getPluginManager().getPermission(name) == null) {
            return net.kyori.adventure.util.TriState.NOT_SET;
        }
        return net.kyori.adventure.util.TriState.byBoolean(current.hasPermission(name));
    }
    @Override public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin) { return perm.addAttachment(plugin); }
    @Override public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin, String name, boolean value) { return perm.addAttachment(plugin, name, value); }
    @Override public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin, int ticks) { return perm.addAttachment(plugin, ticks); }
    @Override public org.bukkit.permissions.PermissionAttachment addAttachment(org.bukkit.plugin.Plugin plugin, String name, boolean value, int ticks) { return perm.addAttachment(plugin, name, value, ticks); }
    @Override public void removeAttachment(org.bukkit.permissions.PermissionAttachment attachment) { perm.removeAttachment(attachment); }
    @Override public void recalculatePermissions() { perm.recalculatePermissions(); }
    @Override public java.util.Set<org.bukkit.permissions.PermissionAttachmentInfo> getEffectivePermissions() { return perm.getEffectivePermissions(); }
    @Override public org.bukkit.inventory.MainHand getMainHand() { return getHandle().getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? org.bukkit.inventory.MainHand.RIGHT : org.bukkit.inventory.MainHand.LEFT; }
    @Override public int getEnchantmentSeed() { return getHandle().getEnchantmentSeed(); }
    @Override public org.bukkit.inventory.ItemStack getItemInHand() { return getEquipment().getItemInMainHand(); }
    @Override public void setItemInHand(org.bukkit.inventory.ItemStack item) { getEquipment().setItemInMainHand(item); }
    @Override public org.bukkit.inventory.EntityEquipment getEquipment() { return inventory; }
    @Override public boolean isDeeplySleeping() { return getHandle().isSleepingLongEnough(); }
    @Override public int getSleepTicks() { return getHandle().getSleepTimer(); }
    @Override public boolean isBlocking() { return getHandle().isBlocking(); }
    @Override public org.bukkit.inventory.ItemStack getItemInUse() { return getActiveItem(); }
    @Override public int getExpToLevel() { return getHandle().getXpNeededForNextLevel(); }
    @Override public float getAttackCooldown() { return getHandle().getAttackStrengthScale(0); }
    @Override public void setHurtDirection(float direction) { if (!Float.isFinite(direction)) throw new IllegalArgumentException("nonfinite direction"); requireWritable(); ((dev.meldrite.v1201.hook.PlayerDamageTiltPaperAccessMixin) getHandle()).meldrite$setDamageTiltYaw(direction); }
    @Override public float getExhaustion() { return getHandle().getFoodData().getExhaustionLevel(); }
    @Override public void setExhaustion(float exhaustion) { if (!Float.isFinite(exhaustion) || exhaustion < 0) throw new IllegalArgumentException("Invalid exhaustion"); requireWritable(); getHandle().getFoodData().setExhaustion(exhaustion); }
    @Override public float getSaturation() { return getHandle().getFoodData().getSaturationLevel(); }
    @Override public void setSaturation(float saturation) { if (!Float.isFinite(saturation) || saturation < 0) throw new IllegalArgumentException("Invalid saturation"); requireWritable(); getHandle().getFoodData().setSaturation(saturation); }
    @Override public int getFoodLevel() { return getHandle().getFoodData().getFoodLevel(); }
    @Override public void setFoodLevel(int food) { if (food < 0 || food > 20) throw new IllegalArgumentException("Food outside [0,20]"); requireWritable(); getHandle().getFoodData().setFoodLevel(food); }
    // Remaining API gaps generated by tools/GenerateEntityApi.java.
    @Override public void closeInventory() { closeInventory(org.bukkit.event.inventory.InventoryCloseEvent.Reason.PLUGIN); }
    @Override public void closeInventory(org.bukkit.event.inventory.InventoryCloseEvent.Reason reason) {
        AbstractContainerMenu handler = getHandle().containerMenu;
        dev.meldrite.v1201.compat.InventoryEventBridge.pushCloseReason(reason);
        try {
            if (getHandle() instanceof ServerPlayer serverPlayer) serverPlayer.closeContainer();
            else if (handler != null && handler != getHandle().inventoryMenu) handler.removed(getHandle());
        } finally {
            dev.meldrite.v1201.compat.InventoryEventBridge.popCloseReason();
        }
        CraftInventory.unregisterViewer(inventory.getInventory(), this);
        if (handler != null) {
            for (net.minecraft.world.inventory.Slot slot : handler.slots) CraftInventory.unregisterViewer(slot.container, this);
        }
    }
    @Override public boolean discoverRecipe(org.bukkit.NamespacedKey recipe) { return discoverRecipes(java.util.List.of(java.util.Objects.requireNonNull(recipe))) > 0; }
    @Override public int discoverRecipes(java.util.Collection<org.bukkit.NamespacedKey> recipes) {
        requireWritable();
        return getHandle().awardRecipes(resolveRecipes(recipes));
    }
    @Override public boolean dropItem(boolean all) { return getHandle() instanceof ServerPlayer player && player.drop(all); }
    @Override public org.bukkit.entity.Firework fireworkBoost(org.bukkit.inventory.ItemStack fireworkItem) {
        java.util.Objects.requireNonNull(fireworkItem, "fireworkItemStack");
        if (fireworkItem.getType() != org.bukkit.Material.FIREWORK_ROCKET) throw new IllegalArgumentException("fireworkItemStack must be a firework rocket");
        requireWritable();
        var nativeWorld = getHandle().level();
        var rocket = new net.minecraft.world.entity.projectile.FireworkRocketEntity(nativeWorld,
                org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asNMSCopy(fireworkItem), getHandle());
        return nativeWorld.addFreshEntity(rocket)
                ? (org.bukkit.entity.Firework) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(rocket)
                : null;
    }
    @Override public org.bukkit.Location getBedLocation() {
        if (!getHandle().isSleeping()) throw new IllegalStateException("Not sleeping");
        BlockPos position = getHandle().getSleepingPos().orElseThrow(() -> new IllegalStateException("Sleeping position missing"));
        return new org.bukkit.Location(getWorld(), position.getX(), position.getY(), position.getZ());
    }
    @Override public int getCooldown(org.bukkit.Material material) {
        Item item = item(material);
        var manager = cooldownManager();
        var entry = manager.cooldowns.get(item);
        return entry == null ? 0 : Math.max(0, entry.endTime - manager.tickCount);
    }
    @Override public java.util.Set<org.bukkit.NamespacedKey> getDiscoveredRecipes() {
        if (!(getHandle() instanceof ServerPlayer player)) return java.util.Set.of();
        var book = player.getRecipeBook();
        var manager = player.server.getRecipeManager();
        var discovered = new java.util.LinkedHashSet<org.bukkit.NamespacedKey>();
        for (ResourceLocation id : manager.getRecipeIds().toList()) if (book.contains(id)) discovered.add(org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey.fromMinecraft(id));
        return java.util.Set.copyOf(discovered);
    }
    @Override public org.bukkit.inventory.Inventory getEnderChest() { return enderChest; }
    @Override public org.bukkit.entity.FishHook getFishHook() {
        var hook = getHandle().fishing;
        return hook == null || hook.isRemoved() ? null : (org.bukkit.entity.FishHook) dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(hook);
    }
    @Override public org.bukkit.GameMode getGameMode() {
        if (getHandle() instanceof ServerPlayer player) return bukkitGameMode(player.gameMode.getGameModeForPlayer());
        return org.bukkit.GameMode.SURVIVAL;
    }
    @Override public org.bukkit.inventory.PlayerInventory getInventory() { return inventory; }
    @Override public org.bukkit.inventory.ItemStack getItemOnCursor() { return org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asCraftMirror(getHandle().containerMenu.getCarried()); }
    @Override public org.bukkit.Location getLastDeathLocation() { return getHandle().getLastDeathLocation().map(this::location).orElse(null); }
    @Override public org.bukkit.inventory.InventoryView getOpenInventory() {
        if (getHandle() instanceof ServerPlayer player) {
            return dev.meldrite.v1201.compat.InventoryEventBridge.bukkitView(player, player.containerMenu);
        }
        return new CraftInventoryView(this, getHandle().containerMenu, inventory);
    }
    @Override public org.bukkit.Location getPotentialBedLocation() {
        if (!(getHandle() instanceof ServerPlayer player)) return null;
        BlockPos position = player.getRespawnPosition();
        if (position == null) return null;
        ServerLevel world = player.server.getLevel(player.getRespawnDimension());
        return world == null ? null : location(world, position);
    }
    @Override public int getSaturatedRegenRate() { return hungerAccess().meldrite$getSaturatedRegenRate(); }
    @Override public org.bukkit.entity.Entity getShoulderEntityLeft() { return shoulderEntity(getHandle().getShoulderEntityLeft()); }
    @Override public org.bukkit.entity.Entity getShoulderEntityRight() { return shoulderEntity(getHandle().getShoulderEntityRight()); }
    @Override public int getStarvationRate() { return hungerAccess().meldrite$getStarvationRate(); }
    @Override public int getUnsaturatedRegenRate() { return hungerAccess().meldrite$getUnsaturatedRegenRate(); }
    @Override public boolean hasCooldown(org.bukkit.Material material) { return cooldownManager().isOnCooldown(item(material)); }
    @Override public boolean hasDiscoveredRecipe(org.bukkit.NamespacedKey recipe) {
        java.util.Objects.requireNonNull(recipe, "recipe");
        return getHandle() instanceof ServerPlayer player
                && player.getRecipeBook().contains(org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey.toMinecraft(recipe));
    }
    @Override public org.bukkit.inventory.InventoryView openAnvil(org.bukkit.Location location, boolean force) { return openBlockMenu(location, force, org.bukkit.Material.ANVIL); }
    @Override public org.bukkit.inventory.InventoryView openCartographyTable(org.bukkit.Location location, boolean force) { return openBlockMenu(location, force, org.bukkit.Material.CARTOGRAPHY_TABLE); }
    @Override public org.bukkit.inventory.InventoryView openEnchanting(org.bukkit.Location location, boolean force) { return openBlockMenu(location, force, org.bukkit.Material.ENCHANTING_TABLE); }
    @Override public org.bukkit.inventory.InventoryView openGrindstone(org.bukkit.Location location, boolean force) { return openBlockMenu(location, force, org.bukkit.Material.GRINDSTONE); }
    @Override public org.bukkit.inventory.InventoryView openInventory(org.bukkit.inventory.Inventory inventory) {
        java.util.Objects.requireNonNull(inventory, "inventory");
        if (!(getHandle() instanceof ServerPlayer player)) return null;
        if (!(inventory instanceof CraftInventory craft)) throw new IllegalArgumentException("Inventory is not a native CraftInventory");
        return openInventory(player, craft, craft.getTitle());
    }
    private org.bukkit.inventory.InventoryView openInventory(ServerPlayer player, CraftInventory craft, String title) {
        var factory = new net.minecraft.world.SimpleMenuProvider(
                (syncId, playerInventory, ignored) -> org.bukkit.craftbukkit.v1_20_R1.inventory.CraftContainerScreenHandler.create(
                        syncId, playerInventory, craft, player, title),
                org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromString(title)[0]);
        if (player.openMenu(factory).isEmpty()) return null;
        openedInventoryHandler = player.containerMenu;
        openedInventoryView = (CraftInventoryView) dev.meldrite.v1201.compat.InventoryEventBridge
                .bukkitView(player, player.containerMenu);
        return openedInventoryView;
    }
    @Override public void openInventory(org.bukkit.inventory.InventoryView view) {
        java.util.Objects.requireNonNull(view, "view");
        if (view.getPlayer() != this) throw new IllegalArgumentException("InventoryView belongs to another player");
        if (!(getHandle() instanceof ServerPlayer player)) return;
        if (!(view.getTopInventory() instanceof CraftInventory craft)) throw new IllegalArgumentException("Inventory is not a native CraftInventory");
        openInventory(player, craft, view.getTitle());
    }
    @Override public org.bukkit.inventory.InventoryView openLoom(org.bukkit.Location location, boolean force) { return openBlockMenu(location, force, org.bukkit.Material.LOOM); }
    @Override public org.bukkit.inventory.InventoryView openMerchant(org.bukkit.entity.Villager villager, boolean force) {
        java.util.Objects.requireNonNull(villager, "villager");
        return openMerchant((org.bukkit.inventory.Merchant) villager, force);
    }
    @Override public org.bukkit.inventory.InventoryView openMerchant(org.bukkit.inventory.Merchant merchant, boolean force) {
        java.util.Objects.requireNonNull(merchant, "merchant");
        if (!(getHandle() instanceof ServerPlayer player)) return null;
        if (merchant.isTrading()) {
            if (!force) return null;
            org.bukkit.entity.HumanEntity trader = merchant.getTrader();
            if (trader != null) trader.closeInventory();
        }
        net.minecraft.world.item.trading.Merchant nativeMerchant;
        net.minecraft.network.chat.Component displayName;
        if (merchant instanceof org.bukkit.craftbukkit.v1_20_R1.inventory.CraftMerchant craft) {
            nativeMerchant = craft.getMerchant();
            displayName = nativeMerchant instanceof org.bukkit.craftbukkit.v1_20_R1.inventory.CraftMerchantCustom.MinecraftMerchant custom
                    ? custom.getTitle() : ((net.minecraft.world.entity.Entity) nativeMerchant).getDisplayName();
        } else if (merchant instanceof CraftEntity craft && craft.getHandle() instanceof net.minecraft.world.item.trading.Merchant nativeHandle) {
            nativeMerchant = nativeHandle;
            displayName = craft.getHandle().getDisplayName();
        } else {
            throw new IllegalArgumentException("Unsupported merchant implementation: " + merchant.getClass().getName());
        }
        int level = nativeMerchant instanceof net.minecraft.world.entity.npc.Villager villager
                ? villager.getVillagerData().getLevel() : 1;
        requireWritable();
        nativeMerchant.setTradingPlayer(player);
        nativeMerchant.openTradingScreen(player, displayName, level);
        if (!(player.containerMenu instanceof net.minecraft.world.inventory.MerchantMenu)
                || ((dev.meldrite.v1201.hook.MerchantScreenHandlerAccess) player.containerMenu).meldrite$getMerchant() != nativeMerchant) {
            nativeMerchant.setTradingPlayer(null);
            return null;
        }
        return getOpenInventory();
    }
    @Override public void openSign(org.bukkit.block.Sign sign, org.bukkit.block.sign.Side side) {
        java.util.Objects.requireNonNull(sign, "sign");
        java.util.Objects.requireNonNull(side, "side");
        if (!(getHandle() instanceof ServerPlayer player)) return;
        var block = sign.getBlock();
        if (!(block.getWorld() instanceof org.bukkit.craftbukkit.v1_20_R1.CraftWorld world)) throw new IllegalArgumentException("Sign requires a native world");
        var position = new BlockPos(block.getX(), block.getY(), block.getZ());
        if (!(world.getHandle().getBlockEntity(position) instanceof net.minecraft.world.level.block.entity.SignBlockEntity signEntity)) return;
        requireWritable();
        player.openTextEdit(signEntity, side == org.bukkit.block.sign.Side.FRONT);
    }
    @Override public org.bukkit.inventory.InventoryView openSmithingTable(org.bukkit.Location location, boolean force) { return openBlockMenu(location, force, org.bukkit.Material.SMITHING_TABLE); }
    @Override public org.bukkit.inventory.InventoryView openStonecutter(org.bukkit.Location location, boolean force) { return openBlockMenu(location, force, org.bukkit.Material.STONECUTTER); }
    @Override public org.bukkit.inventory.InventoryView openWorkbench(org.bukkit.Location location, boolean force) { return openBlockMenu(location, force, org.bukkit.Material.CRAFTING_TABLE); }
    @Override public org.bukkit.entity.Entity releaseLeftShoulderEntity() { return releaseShoulder(true); }
    @Override public org.bukkit.entity.Entity releaseRightShoulderEntity() { return releaseShoulder(false); }
    @Override public void setCooldown(org.bukkit.Material material, int ticks) { if (ticks < 0) throw new IllegalArgumentException("Cannot have negative cooldown"); cooldownManager().addCooldown(item(material), ticks); }
    @Override public void setEnchantmentSeed(int seed) { requireWritable(); getHandle().enchantmentSeed = seed; }
    @Override public void setGameMode(org.bukkit.GameMode mode) {
        java.util.Objects.requireNonNull(mode, "mode");
        requireWritable();
        if (getHandle() instanceof ServerPlayer player) {
            dev.meldrite.v1201.compat.NativeGameModeChanges.withCause(player,
                    org.bukkit.event.player.PlayerGameModeChangeEvent.Cause.PLUGIN, null,
                    () -> player.setGameMode(net.minecraft.world.level.GameType.byId(mode.getValue())));
        }
    }
    @Override public void setItemOnCursor(org.bukkit.inventory.ItemStack stack) { getHandle().containerMenu.setCarried(org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asNMSCopy(stack)); }
    @Override public void setLastDeathLocation(org.bukkit.Location location) {
        requireWritable();
        if (location == null) { getHandle().setLastDeathLocation(java.util.Optional.empty()); return; }
        location.checkFinite();
        if (!(location.getWorld() instanceof org.bukkit.craftbukkit.v1_20_R1.CraftWorld world)) throw new IllegalArgumentException("Location requires a native world");
        getHandle().setLastDeathLocation(java.util.Optional.of(GlobalPos.of(world.getHandle().dimension(), new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ()))));
    }
    @Override public void setSaturatedRegenRate(int ticks) { requireWritable(); hungerAccess().meldrite$setSaturatedRegenRate(ticks); }
    @Override public void setShoulderEntityLeft(org.bukkit.entity.Entity entity) { setShoulderEntity(entity, true); }
    @Override public void setShoulderEntityRight(org.bukkit.entity.Entity entity) { setShoulderEntity(entity, false); }
    @Override public void setStarvationRate(int ticks) { requireWritable(); hungerAccess().meldrite$setStarvationRate(ticks); }
    @Override public void setUnsaturatedRegenRate(int ticks) { requireWritable(); hungerAccess().meldrite$setUnsaturatedRegenRate(ticks); }
    @Override public boolean setWindowProperty(org.bukkit.inventory.InventoryView.Property property, int value) {
        java.util.Objects.requireNonNull(property, "property");
        var view = getOpenInventory();
        if (property.getType() != view.getType()) return false;
        getHandle().containerMenu.setData(property.getId(), value);
        return true;
    }
    @Override public boolean sleep(org.bukkit.Location location, boolean force) {
        java.util.Objects.requireNonNull(location, "location");
        location.checkFinite();
        if (location.getWorld() != getWorld()) throw new IllegalArgumentException("Cannot sleep across worlds");
        return getHandle().startSleepInBed(new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ())).right().isPresent();
    }
    @Override public boolean undiscoverRecipe(org.bukkit.NamespacedKey recipe) { return undiscoverRecipes(java.util.List.of(java.util.Objects.requireNonNull(recipe))) > 0; }
    @Override public int undiscoverRecipes(java.util.Collection<org.bukkit.NamespacedKey> recipes) {
        requireWritable();
        return getHandle().resetRecipes(resolveRecipes(recipes));
    }
    @Override public void wakeup(boolean setSpawnLocation) {
        if (!getHandle().isSleeping()) throw new IllegalStateException("Cannot wakeup if not sleeping");
        requireWritable();
        getHandle().stopSleepInBed(true, setSpawnLocation);
    }

    private org.bukkit.inventory.InventoryView openBlockMenu(org.bukkit.Location location, boolean force, org.bukkit.Material material) {
        if (!(getHandle() instanceof ServerPlayer player)) return null;
        if (location == null) location = getLocation();
        location.checkFinite();
        if (!(location.getWorld() instanceof org.bukkit.craftbukkit.v1_20_R1.CraftWorld world)) throw new IllegalArgumentException("Location requires a native world");
        if (world.getHandle() != player.serverLevel()) return null;
        BlockPos position = new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        net.minecraft.world.level.block.Block block = block(material);
        var state = world.getHandle().getBlockState(position);
        boolean matchingBlock = state.is(block);
        if (!force && !matchingBlock) return null;
        net.minecraft.world.MenuProvider factory = matchingBlock
                ? state.getMenuProvider(world.getHandle(), position) : null;
        if (factory == null && force) factory = forcedBlockMenu(material);
        if (factory == null) return null;
        requireWritable();
        if (player.openMenu(factory).isEmpty()) return null;
        openedInventoryHandler = null;
        openedInventoryView = null;
        return getOpenInventory();
    }

    private net.minecraft.world.level.block.Block block(org.bukkit.Material material) {
        return switch (material) {
            case ANVIL -> net.minecraft.world.level.block.Blocks.ANVIL;
            case CARTOGRAPHY_TABLE -> net.minecraft.world.level.block.Blocks.CARTOGRAPHY_TABLE;
            case ENCHANTING_TABLE -> net.minecraft.world.level.block.Blocks.ENCHANTING_TABLE;
            case GRINDSTONE -> net.minecraft.world.level.block.Blocks.GRINDSTONE;
            case LOOM -> net.minecraft.world.level.block.Blocks.LOOM;
            case SMITHING_TABLE -> net.minecraft.world.level.block.Blocks.SMITHING_TABLE;
            case STONECUTTER -> net.minecraft.world.level.block.Blocks.STONECUTTER;
            case CRAFTING_TABLE -> net.minecraft.world.level.block.Blocks.CRAFTING_TABLE;
            default -> throw new IllegalArgumentException("Unsupported workbench material: " + material);
        };
    }

    private net.minecraft.world.MenuProvider forcedBlockMenu(org.bukkit.Material material) {
        String title = switch (material) {
            case ANVIL -> "container.repair";
            case CARTOGRAPHY_TABLE -> "container.cartography_table";
            case ENCHANTING_TABLE -> "container.enchant";
            case GRINDSTONE -> "container.grindstone";
            case LOOM -> "container.loom";
            case SMITHING_TABLE -> "upgrade.item";
            case STONECUTTER -> "container.stonecutter";
            case CRAFTING_TABLE -> "container.crafting";
            default -> throw new IllegalArgumentException("Unsupported workbench material: " + material);
        };
        return new net.minecraft.world.SimpleMenuProvider((syncId, playerInventory, player) -> {
            var context = net.minecraft.world.inventory.ContainerLevelAccess.NULL;
            return switch (material) {
                case ANVIL -> new net.minecraft.world.inventory.AnvilMenu(syncId, playerInventory, context);
                case CARTOGRAPHY_TABLE -> new net.minecraft.world.inventory.CartographyTableMenu(syncId, playerInventory, context);
                case ENCHANTING_TABLE -> new net.minecraft.world.inventory.EnchantmentMenu(syncId, playerInventory, context);
                case GRINDSTONE -> new net.minecraft.world.inventory.GrindstoneMenu(syncId, playerInventory, context);
                case LOOM -> new net.minecraft.world.inventory.LoomMenu(syncId, playerInventory, context);
                case SMITHING_TABLE -> new net.minecraft.world.inventory.SmithingMenu(syncId, playerInventory, context);
                case STONECUTTER -> new net.minecraft.world.inventory.StonecutterMenu(syncId, playerInventory, context);
                case CRAFTING_TABLE -> new net.minecraft.world.inventory.CraftingMenu(syncId, playerInventory, context);
                default -> throw new IllegalArgumentException("Unsupported workbench material: " + material);
            };
        }, net.minecraft.network.chat.Component.translatable(title));
    }

    private org.bukkit.entity.Entity shoulderEntity(net.minecraft.nbt.CompoundTag data) {
        if (data == null || data.isEmpty()) return null;
        var entity = net.minecraft.world.entity.EntityType.create(data.copy(), getHandle().level()).orElse(null);
        return entity == null ? null : dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity);
    }

    private void setShoulderEntity(org.bukkit.entity.Entity entity, boolean left) {
        requireWritable();
        var player = getHandle();
        net.minecraft.nbt.CompoundTag data = new net.minecraft.nbt.CompoundTag();
        CraftEntity craft = null;
        if (entity != null) {
            if (!(entity instanceof CraftEntity wrapper)) throw new IllegalArgumentException("Shoulder entity is not a native CraftEntity");
            craft = wrapper;
            var nativeEntity = wrapper.getHandle();
            if (nativeEntity.level() != player.level()) throw new IllegalArgumentException("Shoulder entity must be in the player's world");
            if (!nativeEntity.save(data)) throw new IllegalArgumentException("Shoulder entity cannot be serialized");
        }
        if (left) player.setShoulderEntityLeft(data);
        else player.setShoulderEntityRight(data);
        if (craft != null) craft.remove();
    }

    private org.bukkit.entity.Entity releaseShoulder(boolean left) {
        requireWritable();
        var player = getHandle();
        var data = left ? player.getShoulderEntityLeft() : player.getShoulderEntityRight();
        if (data == null || data.isEmpty()) return null;
        var entity = net.minecraft.world.entity.EntityType.create(data.copy(), player.level()).orElse(null);
        if (entity == null) return null;
        double side = left ? -0.5 : 0.5;
        entity.moveTo(player.getX() + side, player.getY() + 1.2, player.getZ(), player.getYRot(), player.getXRot());
        if (!player.level().addFreshEntity(entity)) return null;
        if (left) player.setShoulderEntityLeft(new net.minecraft.nbt.CompoundTag());
        else player.setShoulderEntityRight(new net.minecraft.nbt.CompoundTag());
        return dev.meldrite.v1201.compat.NativeEntityExtensions.bukkit(entity);
    }

    private net.minecraft.world.item.ItemCooldowns cooldownManager() { return getHandle().getCooldowns(); }
    private HungerManagerPaperAccess hungerAccess() { return (HungerManagerPaperAccess) getHandle().getFoodData(); }
    private java.util.Collection<Recipe<?>> resolveRecipes(java.util.Collection<org.bukkit.NamespacedKey> keys) {
        java.util.Objects.requireNonNull(keys, "recipes");
        var manager = getHandle().level().getServer().getRecipeManager();
        var recipes = new java.util.ArrayList<Recipe<?>>();
        for (var key : keys) {
            var id = org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey.toMinecraft(java.util.Objects.requireNonNull(key, "recipe"));
            manager.byKey(id).ifPresent(recipes::add);
        }
        return recipes;
    }
    private org.bukkit.Location location(GlobalPos position) {
        ServerLevel world = getHandle().level().getServer().getLevel(position.dimension());
        return world == null ? null : location(world, position.pos());
    }
    private static org.bukkit.Location location(ServerLevel world, BlockPos position) {
        var craftWorld = dev.meldrite.v1201.compat.NativeEntityExtensions.world(world);
        return new org.bukkit.Location(craftWorld, position.getX(), position.getY(), position.getZ());
    }
    private static Item item(org.bukkit.Material material) {
        java.util.Objects.requireNonNull(material, "material");
        if (!material.isItem()) throw new IllegalArgumentException("Material is not an item: " + material);
        return dev.meldrite.v1201.compat.NativeItemBridge.item(material);
    }
    private static org.bukkit.GameMode bukkitGameMode(GameType mode) {
        return switch (mode) { case CREATIVE -> org.bukkit.GameMode.CREATIVE; case ADVENTURE -> org.bukkit.GameMode.ADVENTURE; case SPECTATOR -> org.bukkit.GameMode.SPECTATOR; default -> org.bukkit.GameMode.SURVIVAL; };
    }
}
