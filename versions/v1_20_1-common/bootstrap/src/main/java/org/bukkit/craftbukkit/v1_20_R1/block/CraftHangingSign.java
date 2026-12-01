package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.HangingSignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftHangingSign extends CraftSign implements org.bukkit.block.HangingSign {
    public CraftHangingSign(ServerLevel world, BlockPos pos, BlockState state, HangingSignBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public HangingSignBlockEntity getTileEntity() { return (HangingSignBlockEntity) super.getTileEntity(); }
    @Override public HangingSignBlockEntity getSnapshot() { return (HangingSignBlockEntity) super.getSnapshot(); }
}
