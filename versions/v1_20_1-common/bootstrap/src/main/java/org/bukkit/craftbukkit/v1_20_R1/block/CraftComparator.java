package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftComparator extends CraftBlockEntityState<ComparatorBlockEntity> implements org.bukkit.block.Comparator {
    public CraftComparator(ServerLevel world, BlockPos pos, BlockState state, ComparatorBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
}
