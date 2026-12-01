package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftHopper extends CraftLootable<HopperBlockEntity> implements org.bukkit.block.Hopper {
    public CraftHopper(ServerLevel world, BlockPos pos, BlockState state, HopperBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
}
