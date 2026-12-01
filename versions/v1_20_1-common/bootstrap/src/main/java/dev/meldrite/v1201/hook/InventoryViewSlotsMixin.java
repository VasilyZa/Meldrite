package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeMenuInventory;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventory;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies a custom menu's raw slot layout at the authoritative API entry points. */
@Mixin(value = InventoryView.class, remap = false)
public abstract class InventoryViewSlotsMixin {
    @Shadow public abstract Inventory getTopInventory();
    @Shadow public abstract Inventory getBottomInventory();

    @Unique
    private NativeMenuInventory meldrite$projectedInventory() {
        if (getTopInventory() instanceof CraftInventory craft
                && craft.getInventory() instanceof NativeMenuInventory projected) {
            return projected;
        }
        return null;
    }

    @Inject(method = "countSlots", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$countSlots(CallbackInfoReturnable<Integer> callback) {
        NativeMenuInventory projected = meldrite$projectedInventory();
        if (projected != null) callback.setReturnValue(projected.rawSlotCount());
    }

    @Inject(method = "getInventory", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$getInventory(int rawSlot, CallbackInfoReturnable<Inventory> callback) {
        NativeMenuInventory projected = meldrite$projectedInventory();
        if (projected == null) return;
        if (rawSlot == InventoryView.OUTSIDE || rawSlot == -1) {
            callback.setReturnValue(null);
            return;
        }
        if (rawSlot < 0 || rawSlot >= projected.rawSlotCount()) {
            throw new IllegalArgumentException("Slot outside menu: " + rawSlot);
        }
        callback.setReturnValue(projected.inventorySlot(rawSlot) >= 0 ? getTopInventory() : getBottomInventory());
    }

    @Inject(method = "convertSlot", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$convertSlot(int rawSlot, CallbackInfoReturnable<Integer> callback) {
        NativeMenuInventory projected = meldrite$projectedInventory();
        if (projected == null || rawSlot < 0 || rawSlot >= projected.rawSlotCount()) return;
        int inventorySlot = projected.inventorySlot(rawSlot);
        callback.setReturnValue(inventorySlot >= 0 ? inventorySlot : projected.containerSlot(rawSlot));
    }

    @Inject(method = "getSlotType", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$getSlotType(int rawSlot, CallbackInfoReturnable<InventoryType.SlotType> callback) {
        NativeMenuInventory projected = meldrite$projectedInventory();
        if (projected == null || rawSlot < 0 || rawSlot >= projected.rawSlotCount()) return;
        InventoryType.SlotType type = projected.inventorySlot(rawSlot) < 0 && projected.containerSlot(rawSlot) < 9
                ? InventoryType.SlotType.QUICKBAR : InventoryType.SlotType.CONTAINER;
        callback.setReturnValue(type);
    }
}
