package org.bukkit.craftbukkit.v1_20_R1.block;

import dev.meldrite.v1201.compat.NativeSensorRange;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftSculkSensor<T extends SculkSensorBlockEntity> extends CraftBlockEntityState<T> implements org.bukkit.block.SculkSensor {
    public CraftSculkSensor(ServerLevel world, BlockPos pos, BlockState state, T tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public int getLastVibrationFrequency() { return snapshot.getLastVibrationFrequency(); }
    @Override public void setLastVibrationFrequency(int value) { if (value < 0 || value > 15) throw new IllegalArgumentException("Vibration frequency must be between 0 and 15"); snapshot.setLastVibrationFrequency(value); }
    @Override public int getListenerRange() { return snapshot.getListener().getListenerRadius(); }
    @Override public void setListenerRange(int value) { if (value <= 0) throw new IllegalArgumentException("Listener range must be positive"); ((NativeSensorRange) snapshot).meldrite$setRange(value); }
}
