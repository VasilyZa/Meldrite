package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock;
import org.bukkit.event.block.BlockRedstoneEvent;

/** Bukkit current decisions immediately before native redstone commits. */
public final class NativeRedstoneEvents {
    private static final ThreadLocal<Attempt> ATTEMPTS = new ThreadLocal<>();

    public record Change(int current, boolean valid, NativeRedstoneState.Watch watch) {
        public boolean allowed() { return valid && (watch == null || watch.unchanged()); }
    }

    private NativeRedstoneEvents() { }

    public static boolean enabled(Level level) {
        NativeRedstoneState.requireThread(level);
        return level instanceof net.minecraft.server.level.ServerLevel && NativeEntityExtensions.eventsAvailable();
    }

    private static Change decide(NativeRedstoneState.Watch watch, int oldCurrent, int proposed) {
        return decide(watch == null ? List.of() : List.of(watch), oldCurrent, proposed, false);
    }

    private static Change decide(List<NativeRedstoneState.Watch> watches, int oldCurrent, int proposed,
            boolean force) {
        var watch = watches.isEmpty() ? null : watches.get(0);
        if (watch == null) return new Change(oldCurrent, false, null);
        for (var candidate : watches) {
            if (!NativeRedstoneState.ready(candidate)) return new Change(oldCurrent, false, watch);
        }
        if (oldCurrent == proposed && !force) return new Change(proposed, true, watch);
        try (var scope = NativeRedstoneState.enter(watches)) {
            if (scope == null) return new Change(oldCurrent, false, watch);
            int current = current(watch, oldCurrent, proposed);
            for (var candidate : watches) {
                if (!candidate.unchanged()) return new Change(current, false, watch);
            }
            return new Change(current, true, watch);
        }
    }

    public static Change analog(NativeRedstoneState.Watch watch, int oldCurrent, int proposed) {
        Change change = decide(watch, oldCurrent, proposed);
        return new Change(Math.max(0, Math.min(15, change.current)), change.valid, watch);
    }

    public static Change analog(Level world, BlockPos pos, BlockState before, BlockState after,
            IntegerProperty property) {
        int proposed = after.getValue(property);
        if (!enabled(world)) return new Change(proposed, true, null);
        return analog(NativeRedstoneState.watch(world, pos, before), before.getValue(property), proposed);
    }

    public static Change positive(NativeRedstoneState.Watch watch, int oldCurrent, int proposed) {
        Change change = decide(watch, oldCurrent, proposed);
        return new Change(change.current > 0 ? 15 : 0, change.valid, watch);
    }

    public static Change positive(NativeRedstoneState.Watch watch, int oldCurrent, int proposed, boolean force) {
        Change change = decide(watch == null ? List.of() : List.of(watch), oldCurrent, proposed, force);
        return new Change(change.current > 0 ? 15 : 0, change.valid, watch);
    }

    public static Change positive(NativeRedstoneState.Batch batch, int oldCurrent, int proposed) {
        Change change = decide(batch == null ? List.of() : batch.watches(), oldCurrent, proposed, false);
        return new Change(change.current > 0 ? 15 : 0, change.valid, change.watch);
    }

    public static Change binary(Level world, BlockPos pos, BlockState before, BlockState after,
            BooleanProperty property, boolean exact) {
        int proposed = after.getValue(property) ? 15 : 0;
        if (!enabled(world)) return new Change(proposed, true, null);
        return binary(NativeRedstoneState.watch(world, pos, before), before.getValue(property),
                after.getValue(property), exact);
    }

    public static Change binary(NativeRedstoneState.Watch watch, boolean before, boolean after, boolean exact) {
        int proposed = after ? 15 : 0;
        Change change = decide(watch, before ? 15 : 0, proposed);
        boolean accepted = exact ? change.current == proposed : (change.current > 0) == (proposed > 0);
        return new Change(proposed, change.valid && accepted, change.watch);
    }

    public static boolean commit(Level world, BlockPos pos, BlockState state, int flags,
            Change change, Operation<Boolean> original) {
        if (!change.allowed()) return false;
        boolean written = original.call(world, pos, state, flags);
        if (change.watch == null) return written;
        return (written || change.watch.state() == state) && change.watch.written(state);
    }

    public static boolean tripwire(NativeRedstoneState.Batch batch, boolean removing, boolean powered) {
        if (batch == null) return false;
        try (var scope = NativeRedstoneState.enter(batch.watches())) {
            if (scope == null) return false;
            // Approve both endpoints before the native method writes either endpoint.
            int last = batch.watches().size() - 1;
            if (last > 0 && !tripwireEndpoint(batch.watches().get(last), powered)) return false;
            if (!batch.unchanged()) return false;
            if (!removing && !tripwireEndpoint(batch.watches().get(0), powered)) return false;
            return batch.unchanged();
        }
    }

    private static boolean tripwireEndpoint(NativeRedstoneState.Watch watch, boolean powered) {
        int oldCurrent = watch.state().getValue(TripWireHookBlock.POWERED) ? 15 : 0;
        int proposed = powered ? 15 : 0;
        if (oldCurrent == proposed) return true;
        return (current(watch, oldCurrent, proposed) > 0) == powered;
    }

    private static int current(NativeRedstoneState.Watch watch, int oldCurrent, int proposed) {
        if (BlockRedstoneEvent.getHandlerList().getRegisteredListeners().length == 0) return proposed;
        var event = new BlockRedstoneEvent(CraftBlock.at(watch.world(), watch.pos()), oldCurrent, proposed);
        Bukkit.getPluginManager().callEvent(event);
        return event.getNewCurrent();
    }

    public static Attempt attempt(Level world, BlockPos pos) {
        Attempt attempt = new Attempt(world, pos.immutable(), ATTEMPTS.get());
        ATTEMPTS.set(attempt);
        return attempt;
    }

    public static void rejected(Level world, BlockPos pos) {
        for (Attempt attempt = ATTEMPTS.get(); attempt != null; attempt = attempt.previous) {
            if (attempt.world == world && attempt.pos.equals(pos)) attempt.accepted = false;
        }
    }

    /** Carries a rejected void redstone action back to its native caller. */
    public static final class Attempt implements AutoCloseable {
        private final Level world;
        private final BlockPos pos;
        private final Attempt previous;
        private boolean accepted = true;

        private Attempt(Level world, BlockPos pos, Attempt previous) {
            this.world = world;
            this.pos = pos;
            this.previous = previous;
        }

        public boolean accepted() { return accepted; }

        @Override
        public void close() {
            if (previous == null) ATTEMPTS.remove();
            else ATTEMPTS.set(previous);
        }
    }
}
