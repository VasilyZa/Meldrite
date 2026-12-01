package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftFurnaceFurnace extends CraftFurnace {
    public CraftFurnaceFurnace(ServerLevel world, BlockPos pos, BlockState state, FurnaceBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public FurnaceBlockEntity getTileEntity() { return (FurnaceBlockEntity) super.getTileEntity(); }
    @Override public FurnaceBlockEntity getSnapshot() { return (FurnaceBlockEntity) super.getSnapshot(); }
}
