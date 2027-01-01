package dev.meldrite.v1201.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/** Carries Leaf's NO_PLACE flag through vanilla's chunk-write signature. */
public final class NativeBlockPlacement {
    public static final int NO_PLACE = 1024;
    private record Placement(Level world, BlockPos position, BlockState state, boolean enabled) {}
    private static final ThreadLocal<Placement> PLACEMENT = new ThreadLocal<>();

    private NativeBlockPlacement() {}
    public static boolean placementEnabled(Level world, BlockPos position, BlockState state) {
        Placement current = PLACEMENT.get();
        return current == null || current.world != world || !current.position.equals(position) || current.state != state || current.enabled;
    }
    public static BlockState setBlockState(LevelChunk chunk, BlockPos position, BlockState state, int flags,
            java.util.function.Supplier<BlockState> write) {
        Placement previous = PLACEMENT.get();
        boolean enabled = (flags & NO_PLACE) == 0;
        // An ordinary nested write must still mask an outer NO_PLACE, even for the same state and position.
        if (enabled && previous == null) return write.get();
        PLACEMENT.set(new Placement(chunk.getLevel(), position.immutable(), state, enabled));
        try { return write.get(); }
        finally {
            if (previous == null) PLACEMENT.remove();
            else PLACEMENT.set(previous);
        }
    }
}
