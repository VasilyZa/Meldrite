package org.bukkit.craftbukkit.v1_20_R1.util;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Read/write adapter used by code paths that need a generation-access handle. */
public final class DummyGeneratorAccess {
    private final WorldGenLevel world;
    public DummyGeneratorAccess(WorldGenLevel world) { this.world = Objects.requireNonNull(world, "world"); }
    public WorldGenLevel getHandle() { return world; }
    public BlockState getBlockState(BlockPos pos) { return world.getBlockState(pos); }
    public BlockEntity getBlockEntity(BlockPos pos) { return world.getBlockEntity(pos); }
    public boolean setBlock(BlockPos pos, BlockState state, int flags) { return world.setBlock(pos, state, flags, 512); }
}
