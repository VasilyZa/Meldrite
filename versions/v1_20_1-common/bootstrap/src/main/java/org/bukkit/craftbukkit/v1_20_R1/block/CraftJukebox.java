package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryJukebox;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.JukeboxInventory;

public final class CraftJukebox extends CraftBlockEntityState<JukeboxBlockEntity> implements org.bukkit.block.Jukebox {
    public CraftJukebox(ServerLevel world, BlockPos position, BlockState state, JukeboxBlockEntity tile, boolean useSnapshot) {
        super(world, position, state, tile, useSnapshot);
    }

    @Override public Material getPlaying() { return getRecord().getType(); }
    @Override public void setPlaying(Material material) { setRecord(material == null ? null : new ItemStack(material)); }
    @Override public boolean hasRecord() { return state.getValue(JukeboxBlock.HAS_RECORD) && !snapshot.getFirstItem().isEmpty(); }
    @Override public ItemStack getRecord() { return CraftItemStack.asBukkitCopy(snapshot.getFirstItem()); }
    @Override public void setRecord(ItemStack record) {
        var item = CraftItemStack.asNMSCopy(record);
        snapshot.items.set(0, item);
        snapshot.recordStartedTick = snapshot.tickCount;
        snapshot.isPlaying = !item.isEmpty();
        state = state.setValue(JukeboxBlock.HAS_RECORD, !item.isEmpty());
    }

    private JukeboxBlockEntity live() {
        if (!isPlaced()) return null;
        requireLiveWorld();
        return world.getBlockEntity(position) instanceof JukeboxBlockEntity jukebox ? jukebox : null;
    }

    @Override public boolean isPlaying() { JukeboxBlockEntity live = live(); return live != null && live.isRecordPlaying(); }
    @Override public boolean startPlaying() {
        JukeboxBlockEntity live = live();
        if (live == null || !(live.getFirstItem().getItem() instanceof RecordItem) || live.isRecordPlaying()) return false;
        live.startPlaying();
        return true;
    }
    @Override public void stopPlaying() { JukeboxBlockEntity live = live(); if (live != null) live.stopPlaying(); }
    @Override public boolean eject() {
        JukeboxBlockEntity live = live();
        if (live == null || live.getFirstItem().isEmpty()) return false;
        live.popOutRecord();
        return true;
    }
    @Override public JukeboxInventory getSnapshotInventory() { return new CraftInventoryJukebox(snapshot, this); }
    @Override public JukeboxInventory getInventory() {
        if (generationRegion != null) {
            generationRegion.getHandle();
            return getSnapshotInventory();
        }
        JukeboxBlockEntity live = live();
        return new CraftInventoryJukebox(live == null ? snapshot : live, this);
    }
    @Override public boolean update(boolean force, boolean applyPhysics) {
        state = state.setValue(JukeboxBlock.HAS_RECORD, !snapshot.getFirstItem().isEmpty());
        if (!super.update(force, applyPhysics)) return false;
        if (generationRegion != null) return true;
        JukeboxBlockEntity live = live();
        if (live != null) {
            live.items.set(0, snapshot.getFirstItem().copy());
            if (live.getFirstItem().getItem() instanceof RecordItem) live.startPlaying();
            else live.stopPlaying();
        }
        return true;
    }
}
