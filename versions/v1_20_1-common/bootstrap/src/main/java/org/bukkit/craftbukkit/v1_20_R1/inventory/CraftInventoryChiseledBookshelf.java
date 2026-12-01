package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import org.bukkit.block.ChiseledBookshelf;

public class CraftInventoryChiseledBookshelf extends CraftInventory implements org.bukkit.inventory.ChiseledBookshelfInventory {
    public CraftInventoryChiseledBookshelf(ChiseledBookShelfBlockEntity tile, ChiseledBookshelf holder) { super(tile, holder, org.bukkit.event.inventory.InventoryType.CHISELED_BOOKSHELF); }
    @Override public ChiseledBookshelf getHolder() { return (ChiseledBookshelf) super.getHolder(); }

    @Override public void setItem(int slot, org.bukkit.inventory.ItemStack item) {
        if (slot < 0 || slot >= getSize()) throw new IndexOutOfBoundsException("slot: " + slot);
        var tile = (ChiseledBookShelfBlockEntity) inventory;
        var replacement = CraftItemStack.asNMSCopy(item);
        if (tile.getLevel() != null) {
            if (replacement.isEmpty()) { inventory.removeItemNoUpdate(slot); inventory.setChanged(); }
            else super.setItem(slot, item);
            return;
        }
        if (!replacement.isEmpty() && !replacement.is(net.minecraft.tags.ItemTags.BOOKSHELF_BOOKS)) return;
        var nbt = tile.saveWithoutMetadata();
        var contents = net.minecraft.core.NonNullList.withSize(getSize(), net.minecraft.world.item.ItemStack.EMPTY);
        net.minecraft.world.ContainerHelper.loadAllItems(nbt, contents);
        contents.set(slot, replacement);
        net.minecraft.world.ContainerHelper.saveAllItems(nbt, contents);
        nbt.putInt("last_interacted_slot", slot);
        tile.load(nbt);
    }
}
