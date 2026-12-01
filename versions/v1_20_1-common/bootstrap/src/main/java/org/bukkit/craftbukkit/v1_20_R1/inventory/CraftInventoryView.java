package org.bukkit.craftbukkit.v1_20_R1.inventory;

import java.util.Objects;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;

/** Live view of a player's current native screen handler. */
public final class CraftInventoryView extends InventoryView {
    private final HumanEntity player;
    private final Inventory top;
    private final Inventory bottom;
    private final InventoryType type;
    private final AbstractContainerMenu handler;
    private String title;

    public CraftInventoryView(HumanEntity player, Inventory top, Inventory bottom, InventoryType type, String title) {
        this(player, top, bottom, type, title, null);
    }

    public CraftInventoryView(HumanEntity player, Inventory top, AbstractContainerMenu handler) {
        this(player, top, player.getInventory(), inventoryType(handler), title(top, inventoryType(handler)), handler);
    }

    public CraftInventoryView(HumanEntity player, Inventory top, Inventory bottom, InventoryType type,
            String title, AbstractContainerMenu handler) {
        this(player, top, bottom, type, title, handler, true);
    }

    public CraftInventoryView(HumanEntity player, Inventory top, Inventory bottom, InventoryType type,
            String title, AbstractContainerMenu handler, boolean registerViewers) {
        this.player = Objects.requireNonNull(player, "player");
        this.top = Objects.requireNonNull(top, "top");
        this.bottom = Objects.requireNonNull(bottom, "bottom");
        this.type = Objects.requireNonNull(type, "type");
        this.handler = handler;
        this.title = title == null ? type.getDefaultTitle() : title;
        if (registerViewers) {
            CraftInventory.registerViewer(top instanceof CraftInventory craft ? craft.getInventory() : null, player);
            CraftInventory.registerViewer(bottom instanceof CraftInventory craft ? craft.getInventory() : null, player);
        }
    }

    public AbstractContainerMenu getHandle() { return handler; }

    public CraftInventoryView(HumanEntity player, AbstractContainerMenu handler, CraftInventoryPlayer bottom) {
        this(player, topInventory(player, handler, bottom), handler);
    }

    @Override public Inventory getTopInventory() { return top; }
    @Override public Inventory getBottomInventory() { return bottom; }
    @Override public HumanEntity getPlayer() { return player; }
    @Override public InventoryType getType() { return type; }
    @Override public String getTitle() { return title; }
    @Override public String getOriginalTitle() { return title; }
    @Override public void setTitle(String title) { this.title = Objects.requireNonNull(title, "title"); }

    @Override public void setItem(int rawSlot, org.bukkit.inventory.ItemStack stack) {
        if (handler != null && rawSlot >= 0 && rawSlot < handler.slots.size()) {
            handler.getSlot(rawSlot).setByPlayer(CraftItemStack.asNMSCopy(stack));
            return;
        }
        super.setItem(rawSlot, stack);
    }

    @Override public org.bukkit.inventory.ItemStack getItem(int rawSlot) {
        if (handler != null && rawSlot >= 0 && rawSlot < handler.slots.size()) {
            return CraftItemStack.asCraftMirror(handler.getSlot(rawSlot).getItem());
        }
        return super.getItem(rawSlot);
    }

    private static Inventory topInventory(HumanEntity player, AbstractContainerMenu handler, CraftInventoryPlayer bottom) {
        if (handler instanceof net.minecraft.world.inventory.InventoryMenu playerHandler) {
            return new CraftInventoryCrafting(playerHandler.getCraftSlots(),
                    ((dev.meldrite.v1201.hook.PlayerCraftingResultAccess) playerHandler).meldrite$getResult(), player);
        }
        if (handler instanceof net.minecraft.world.inventory.CraftingMenu) {
            var crafting = (dev.meldrite.v1201.hook.CraftingScreenHandlerAccess) handler;
            return new CraftInventoryCrafting(crafting.meldrite$getInput(), crafting.meldrite$getResult(), player);
        }
        var input = handler.slots.isEmpty() ? null : handler.getSlot(0).container;
        if (handler instanceof net.minecraft.world.inventory.ItemCombinerMenu forging) {
            var context = ((dev.meldrite.v1201.hook.ForgingScreenHandlerPaperAccessMixin) handler).meldrite$getContext();
            var location = context.evaluate((world, pos) -> world instanceof net.minecraft.server.level.ServerLevel serverWorld
                    ? new org.bukkit.Location(dev.meldrite.v1201.compat.NativeEntityExtensions.world(serverWorld), pos.getX(), pos.getY(), pos.getZ()) : null).orElse(null);
            var result = handler.getSlot(forging.getResultSlot()).container;
            if (handler instanceof net.minecraft.world.inventory.AnvilMenu anvil) return new CraftInventoryAnvil(location, input, result, anvil);
            if (handler instanceof net.minecraft.world.inventory.SmithingMenu) return new CraftInventorySmithing(location, input, (net.minecraft.world.inventory.ResultContainer) result);
        }
        if (handler instanceof net.minecraft.world.inventory.StonecutterMenu) return new CraftInventoryStonecutter(input, handler.getSlot(1).container);
        if (handler instanceof net.minecraft.world.inventory.CartographyTableMenu) return new CraftInventoryCartography(input, handler.getSlot(2).container);
        if (handler instanceof net.minecraft.world.inventory.GrindstoneMenu) return new CraftInventoryGrindstone(input, handler.getSlot(2).container);
        if (handler instanceof net.minecraft.world.inventory.LoomMenu) return new CraftInventoryLoom(input, handler.getSlot(3).container);
        if (handler instanceof net.minecraft.world.inventory.EnchantmentMenu) return new CraftInventoryEnchanting(input);
        if (handler instanceof net.minecraft.world.inventory.BeaconMenu) return new CraftInventoryBeacon(input);
        if (handler instanceof net.minecraft.world.inventory.MerchantMenu) return new CraftInventoryMerchant(
                ((dev.meldrite.v1201.hook.MerchantScreenHandlerAccess) handler).meldrite$getMerchant(), (net.minecraft.world.inventory.MerchantContainer) input);
        net.minecraft.world.Container nativeInventory = firstNonPlayerInventory(handler, bottom.getInventory());
        if (!completeContainer(handler, bottom.getInventory(), nativeInventory)) {
            nativeInventory = new dev.meldrite.v1201.compat.NativeMenuInventory(handler, bottom.getInventory());
        }
        return new CraftInventory(nativeInventory, player, inventoryType(handler));
    }

    private static boolean completeContainer(AbstractContainerMenu handler, net.minecraft.world.Container player,
            net.minecraft.world.Container inventory) {
        if (inventory == null) return false;
        int index = 0;
        boolean playerSlotsStarted = false;
        for (net.minecraft.world.inventory.Slot slot : handler.slots) {
            if (slot.container == player) {
                playerSlotsStarted = true;
            } else {
                if (playerSlotsStarted || slot.container != inventory || slot.getContainerSlot() != index++) return false;
            }
        }
        return index == inventory.getContainerSize();
    }

    private static net.minecraft.world.Container firstNonPlayerInventory(AbstractContainerMenu handler, net.minecraft.world.entity.player.Inventory playerInventory) {
        for (net.minecraft.world.inventory.Slot slot : handler.slots) {
            if (slot.container != playerInventory) return slot.container;
        }
        return null;
    }

    public static InventoryType inventoryType(AbstractContainerMenu handler) {
        if (handler instanceof net.minecraft.world.inventory.InventoryMenu) return InventoryType.CRAFTING;
        // getType() throws for valid menus constructed without a registered factory type.
        MenuType<?> type = ((dev.meldrite.v1201.compat.ScreenHandlerBukkitViewAccess) handler)
                .meldrite$getNullableType();
        if (type == MenuType.CRAFTING) return InventoryType.WORKBENCH;
        if (type == MenuType.ANVIL) return InventoryType.ANVIL;
        if (type == MenuType.BEACON) return InventoryType.BEACON;
        if (type == MenuType.BLAST_FURNACE) return InventoryType.BLAST_FURNACE;
        if (type == MenuType.BREWING_STAND) return InventoryType.BREWING;
        if (type == MenuType.CARTOGRAPHY_TABLE) return InventoryType.CARTOGRAPHY;
        if (type == MenuType.ENCHANTMENT) return InventoryType.ENCHANTING;
        if (type == MenuType.FURNACE) return InventoryType.FURNACE;
        if (type == MenuType.GRINDSTONE) return InventoryType.GRINDSTONE;
        if (type == MenuType.HOPPER) return InventoryType.HOPPER;
        if (type == MenuType.LECTERN) return InventoryType.LECTERN;
        if (type == MenuType.LOOM) return InventoryType.LOOM;
        if (type == MenuType.MERCHANT) return InventoryType.MERCHANT;
        if (type == MenuType.SHULKER_BOX) return InventoryType.SHULKER_BOX;
        if (type == MenuType.SMITHING) return InventoryType.SMITHING;
        if (type == MenuType.SMOKER) return InventoryType.SMOKER;
        if (type == MenuType.STONECUTTER) return InventoryType.STONECUTTER;
        if (type == MenuType.GENERIC_3x3) return InventoryType.DISPENSER;
        if (type == MenuType.GENERIC_9x1 || type == MenuType.GENERIC_9x2
                || type == MenuType.GENERIC_9x3 || type == MenuType.GENERIC_9x4
                || type == MenuType.GENERIC_9x5 || type == MenuType.GENERIC_9x6) {
            return InventoryType.CHEST;
        }
        return InventoryType.CHEST;
    }

    private static String title(Inventory top, InventoryType fallback) {
        return top instanceof CraftInventory craft ? craft.getTitle() : fallback.getDefaultTitle();
    }
}
