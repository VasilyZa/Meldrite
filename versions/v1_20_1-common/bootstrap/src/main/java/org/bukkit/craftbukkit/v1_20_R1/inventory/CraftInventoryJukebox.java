package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.bukkit.block.Jukebox;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.JukeboxInventory;

public final class CraftInventoryJukebox extends CraftInventory implements JukeboxInventory {
    private final Jukebox holder;

    public CraftInventoryJukebox(JukeboxBlockEntity inventory, Jukebox holder) {
        super(inventory, holder, InventoryType.JUKEBOX);
        this.holder = holder;
    }

    @Override public void setRecord(ItemStack record) { setItem(0, record); }
    @Override public ItemStack getRecord() { return getItem(0); }
    @Override public Jukebox getHolder() { return holder; }

    @Override public void setItem(int slot, ItemStack record) {
        checkIndex(slot);
        JukeboxBlockEntity jukebox = (JukeboxBlockEntity) inventory;
        var item = CraftItemStack.asNMSCopy(record);
        jukebox.items.set(0, item);
        jukebox.isPlaying = !item.isEmpty();
        jukebox.recordStartedTick = jukebox.tickCount;
        if (jukebox.getLevel() != null && jukebox.getLevel().getBlockEntity(jukebox.getBlockPos()) == jukebox) {
            var state = jukebox.getLevel().getBlockState(jukebox.getBlockPos());
            jukebox.getLevel().setBlock(jukebox.getBlockPos(), state.setValue(net.minecraft.world.level.block.JukeboxBlock.HAS_RECORD, !item.isEmpty()), 3);
            if (item.isEmpty()) jukebox.stopPlaying();
            else jukebox.startPlaying();
        }
        jukebox.setChanged();
    }

    @Override public void clear() { setItem(0, null); }
}
