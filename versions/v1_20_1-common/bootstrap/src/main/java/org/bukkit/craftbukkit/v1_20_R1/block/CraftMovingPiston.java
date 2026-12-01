package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftMovingPiston extends CraftBlockEntityState<PistonMovingBlockEntity> implements io.papermc.paper.block.MovingPiston {
    public CraftMovingPiston(ServerLevel world, BlockPos pos, BlockState state, PistonMovingBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public org.bukkit.block.data.BlockData getMovingBlock() { return org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData.fromData(tileEntity.getMovedState()); }
    @Override public org.bukkit.block.BlockFace getDirection() { return CraftBlock.notchToBlockFace(tileEntity.getDirection()); }
    @Override public boolean isExtending() { return tileEntity.isExtending(); }
    @Override public boolean isPistonHead() { return tileEntity.isSourcePiston(); }
}
