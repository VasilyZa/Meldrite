package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.CalibratedSculkSensorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftCalibratedSculkSensor extends CraftSculkSensor<CalibratedSculkSensorBlockEntity> implements org.bukkit.block.CalibratedSculkSensor {
    public CraftCalibratedSculkSensor(ServerLevel world, BlockPos pos, BlockState state, CalibratedSculkSensorBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
}
