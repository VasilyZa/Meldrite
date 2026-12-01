package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.entity.DropperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftDropper extends CraftLootable<DropperBlockEntity> implements org.bukkit.block.Dropper {
    public CraftDropper(ServerLevel world, BlockPos pos, BlockState state, DropperBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public void drop() { requirePlaced(); if (world.getBlockState(position).getBlock() instanceof DropperBlock block) block.dispenseFrom(world, position); }
}
