package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.ConduitBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftConduit extends CraftBlockEntityState<ConduitBlockEntity> implements org.bukkit.block.Conduit {
    public CraftConduit(ServerLevel world, BlockPos pos, BlockState state, ConduitBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
}
