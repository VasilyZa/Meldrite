package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryLectern;
import org.bukkit.inventory.Inventory;

public final class CraftLectern extends CraftBlockEntityState<LecternBlockEntity> implements org.bukkit.block.Lectern {
    public CraftLectern(ServerLevel world, BlockPos position, BlockState state, LecternBlockEntity tile, boolean useSnapshot) {
        super(world, position, state, tile, useSnapshot);
    }

    @Override public int getPage() { return snapshot.getPage(); }
    @Override public void setPage(int page) {
        snapshot.page = net.minecraft.util.Mth.clamp(page, 0, Math.max(0, snapshot.pageCount - 1));
    }
    @Override public Inventory getSnapshotInventory() { return new CraftInventoryLectern(snapshot, this); }
    @Override public Inventory getInventory() {
        if (generationRegion != null) {
            generationRegion.getHandle();
            return getSnapshotInventory();
        }
        requireLiveWorld();
        LecternBlockEntity current = isPlaced() && world.getBlockEntity(position) instanceof LecternBlockEntity lectern ? lectern : snapshot;
        return new CraftInventoryLectern(current, this);
    }

    @Override public boolean update(boolean force, boolean applyPhysics) {
        if (!super.update(force, applyPhysics)) return false;
        if (!isPlaced() || generationRegion != null) return true;
        if (world.getBlockEntity(position) instanceof LecternBlockEntity lectern) {
            LecternBlock.resetBookState(null, world, position, world.getBlockState(position), lectern.hasBook());
            LecternBlock.signalPageChange(world, position, world.getBlockState(position));
        }
        return true;
    }
}
