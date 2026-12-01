package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.world.level.block.entity.LecternBlockEntity;
import org.bukkit.block.Lectern;
import org.bukkit.event.inventory.InventoryType;

public final class CraftInventoryLectern extends CraftInventory {
    private final LecternBlockEntity lectern;

    public CraftInventoryLectern(LecternBlockEntity lectern, Lectern holder) {
        super(lectern.bookAccess, holder, InventoryType.LECTERN);
        this.lectern = lectern;
    }

    @Override public void setItem(int slot, org.bukkit.inventory.ItemStack item) {
        checkIndex(slot);
        lectern.setBook(CraftItemStack.asNMSCopy(item));
        if (lectern.getLevel() != null && lectern.getLevel().getBlockEntity(lectern.getBlockPos()) == lectern) {
            net.minecraft.world.level.block.LecternBlock.resetBookState(null, lectern.getLevel(), lectern.getBlockPos(), lectern.getBlockState(), lectern.hasBook());
        }
    }

    @Override public void clear() { setItem(0, null); }
}
