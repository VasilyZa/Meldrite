package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryChiseledBookshelf;
import org.bukkit.inventory.ChiseledBookshelfInventory;

public class CraftChiseledBookshelf extends CraftBlockEntityState<ChiseledBookShelfBlockEntity> implements org.bukkit.block.ChiseledBookshelf {
    public CraftChiseledBookshelf(ServerLevel world, BlockPos pos, BlockState state, ChiseledBookShelfBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public int getLastInteractedSlot() { return snapshot.getLastInteractedSlot(); }
    @Override public void setLastInteractedSlot(int slot) { snapshot.lastInteractedSlot = slot; }
    @Override public ChiseledBookshelfInventory getInventory() { return new CraftInventoryChiseledBookshelf(liveTile(), this); }
    @Override public ChiseledBookshelfInventory getSnapshotInventory() { return new CraftInventoryChiseledBookshelf(snapshot, this); }
    @Override public int getSlot(org.bukkit.util.Vector vector) {
        java.util.Objects.requireNonNull(vector, "clickVector").checkFinite();
        var facing = state.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING);
        double x = switch (facing) { case NORTH -> 1 - vector.getX(); case SOUTH -> vector.getX(); case WEST -> vector.getZ(); case EAST -> 1 - vector.getZ(); default -> -1; };
        if (x < 0) return -1;
        return (vector.getY() >= 0.5 ? 0 : 3) + (x < 0.375 ? 0 : x < 0.6875 ? 1 : 2);
    }
    @Override public boolean update(boolean force, boolean physics) {
        for (int i = 0; i < 6; i++) state = state.setValue(net.minecraft.world.level.block.ChiseledBookShelfBlock.SLOT_OCCUPIED_PROPERTIES.get(i), !snapshot.getItem(i).isEmpty());
        return super.update(force, physics);
    }
}
