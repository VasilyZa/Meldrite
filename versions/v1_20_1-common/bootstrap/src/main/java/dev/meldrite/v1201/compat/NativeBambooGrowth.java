package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Defers the two native leaf changes until the new bamboo segment is accepted. */
public final class NativeBambooGrowth {
    private record Write(BlockPos pos, BlockState state, int flags, Operation<Boolean> operation,
            NativeNaturalBlockState.Watch observation) { }

    private final ServerLevel world;
    private final BlockPos source;
    private final BlockState sourceState;
    private final NativeNaturalBlockState.Watch destination;
    private final List<Write> leaves = new ArrayList<>(2);

    public NativeBambooGrowth(ServerLevel world, BlockPos source, BlockState sourceState) {
        this.world = world;
        this.source = source.immutable();
        this.sourceState = sourceState;
        this.destination = NativeNaturalBlockState.watch(world, source.above(), source);
    }

    public boolean write(BlockPos pos, BlockState proposed, int flags, Operation<Boolean> original) {
        if (destination == null || destination.sourceState() != sourceState) return false;
        if (!pos.equals(destination.target())) {
            var observation = NativeNaturalBlockState.watch(world, pos, source);
            if (observation == null || !observation.unchanged()) return false;
            leaves.add(new Write(pos.immutable(), proposed, flags, original, observation));
            return true;
        }
        if (!current()) return false;
        var change = NativeNaturalBlockEvents.spread(world, pos, proposed, flags, source, sourceState);
        if (!change.unchanged() || !current()) return false;
        for (Write leaf : leaves) {
            if (!destination.targetUnchanged() || !leaf.observation().targetUnchanged()) return false;
            leaf.operation().call(world, leaf.pos(), leaf.state(), leaf.flags());
        }
        // Native leaf notifications may update the old head's age before the final write.
        if (!destination.targetUnchanged()) return false;
        return original.call(world, pos, change.state(), flags);
    }

    private boolean current() {
        if (!destination.unchanged()) return false;
        for (Write leaf : leaves) {
            if (!leaf.observation().unchanged()) return false;
        }
        return true;
    }
}
