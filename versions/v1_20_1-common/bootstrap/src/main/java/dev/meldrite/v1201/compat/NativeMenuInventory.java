package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Live storage projection for menus backed by multiple containers or custom slots. */
public final class NativeMenuInventory implements Container {
    private final AbstractContainerMenu menu;
    private final List<Slot> slots;
    private final int[] rawToInventory;

    public NativeMenuInventory(AbstractContainerMenu menu, Container playerInventory) {
        this.menu = java.util.Objects.requireNonNull(menu, "menu");
        List<Slot> projected = new ArrayList<>();
        rawToInventory = new int[menu.slots.size()];
        Arrays.fill(rawToInventory, -1);
        for (int raw = 0; raw < menu.slots.size(); raw++) {
            Slot slot = menu.slots.get(raw);
            if (slot.container == playerInventory) continue;
            rawToInventory[raw] = projected.size();
            projected.add(slot);
        }
        slots = List.copyOf(projected);
    }

    public int inventorySlot(int rawSlot) {
        return rawSlot >= 0 && rawSlot < rawToInventory.length ? rawToInventory[rawSlot] : -1;
    }

    public int rawSlotCount() {
        return rawToInventory.length;
    }

    public int containerSlot(int rawSlot) {
        return menu.getSlot(rawSlot).getContainerSlot();
    }

    @Override public int getContainerSize() { return slots.size(); }

    @Override public boolean isEmpty() {
        for (Slot slot : slots) {
            if (slot.hasItem()) return false;
        }
        return true;
    }

    @Override public ItemStack getItem(int index) { return slots.get(index).getItem(); }

    @Override public ItemStack removeItem(int index, int amount) {
        return slots.get(index).remove(amount);
    }

    @Override public ItemStack removeItemNoUpdate(int index) {
        Slot slot = slots.get(index);
        ItemStack current = slot.getItem();
        slot.set(ItemStack.EMPTY);
        return current;
    }

    @Override public void setItem(int index, ItemStack stack) {
        slots.get(index).setByPlayer(stack);
    }

    @Override public void setChanged() {
        for (Slot slot : slots) slot.setChanged();
    }

    @Override public boolean stillValid(Player player) { return menu.stillValid(player); }

    @Override public boolean canPlaceItem(int index, ItemStack stack) {
        return slots.get(index).mayPlace(stack);
    }

    @Override public void clearContent() {
        for (Slot slot : slots) slot.setByPlayer(ItemStack.EMPTY);
    }
}
