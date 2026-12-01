package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BrushableBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftSuspiciousSand extends CraftBrushableBlock implements org.bukkit.block.SuspiciousSand {
    public CraftSuspiciousSand(ServerLevel world, BlockPos pos, BlockState state, BrushableBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
}
