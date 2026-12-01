package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.DaylightDetectorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftDaylightDetector extends CraftBlockEntityState<DaylightDetectorBlockEntity> implements org.bukkit.block.DaylightDetector {
    public CraftDaylightDetector(ServerLevel world, BlockPos pos, BlockState state, DaylightDetectorBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
}
