package dev.meldrite.v1201.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Observations of the cells read by a single native piston plan. */
final class NativePistonState {
    private NativePistonState() { }

    static boolean accessible(ServerLevel world, BlockPos pos) {
        return world.isOutsideBuildHeight(pos) || world.hasChunkAt(pos);
    }

    record Moving(BlockState state, Direction direction, boolean extending, boolean source,
            float previousProgress, float progress, long lastTicked) {
        static Moving capture(PistonMovingBlockEntity entity) {
            return new Moving(entity.getMovedState(), entity.getDirection(), entity.isExtending(),
                    entity.isSourcePiston(), entity.getProgress(0.0F), entity.getProgress(1.0F), entity.getLastTicked());
        }
    }

    record Cell(BlockPos pos, BlockState state, BlockEntity entity, BlockState entityState,
            boolean removed, Moving moving, boolean insideBorder) {
        static Cell capture(ServerLevel world, BlockPos pos, BlockState state) {
            BlockEntity entity = world.getBlockEntity(pos);
            return new Cell(pos.immutable(), state, entity, entity == null ? null : entity.getBlockState(),
                    entity != null && entity.isRemoved(),
                    entity instanceof PistonMovingBlockEntity piston ? Moving.capture(piston) : null,
                    world.getWorldBorder().isWithinBounds(pos));
        }

        boolean unchanged(ServerLevel world) {
            return accessible(world, pos) && world.getBlockState(pos) == state
                    && world.getBlockEntity(pos) == entity
                    && world.getWorldBorder().isWithinBounds(pos) == insideBorder
                    && (entity == null || entity.getLevel() == world && entity.getBlockPos().equals(pos)
                    && entity.getBlockState() == entityState && entity.isRemoved() == removed
                    && (moving == null || moving.equals(Moving.capture((PistonMovingBlockEntity) entity))));
        }
    }
}
