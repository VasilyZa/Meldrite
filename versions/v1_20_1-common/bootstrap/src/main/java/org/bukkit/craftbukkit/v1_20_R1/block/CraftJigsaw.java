package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftJigsaw extends CraftBlockEntityState<JigsawBlockEntity> implements org.bukkit.block.Jigsaw {
    public CraftJigsaw(ServerLevel world, BlockPos pos, BlockState state, JigsawBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
}
