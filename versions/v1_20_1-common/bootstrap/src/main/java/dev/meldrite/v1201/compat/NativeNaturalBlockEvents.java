package dev.meldrite.v1201.compat;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData;
import org.bukkit.event.Cancellable;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPhysicsEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.block.MoistureChangeEvent;
import org.bukkit.event.block.TNTPrimeEvent;

/** Bukkit decisions at native natural-growth, decay and fire commit points. */
public final class NativeNaturalBlockEvents {
    private enum Kind { GROW, FADE, SPREAD, FIRE_SPREAD, FORM, MOISTURE }
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();

    public record Change(boolean allowed, BlockState state, NativeNaturalBlockState.Watch observation) {
        public boolean unchanged() {
            return allowed && (observation == null || observation.unchanged());
        }

        public boolean applied() {
            return allowed && (observation == null || observation.applied(state));
        }
    }

    private NativeNaturalBlockEvents() { }

    public static boolean enabled(Level level) {
        return level instanceof ServerLevel && NativeEntityExtensions.eventsAvailable();
    }

    public static Change grow(Level world, BlockPos pos, BlockState before, BlockState proposed, int flags) {
        return change(Kind.GROW, world, pos, before, proposed, flags, pos, before);
    }

    public static Change grow(ServerLevel world, BlockPos pos, BlockState proposed, int flags,
            BlockPos source, BlockState sourceState) {
        return change(Kind.GROW, world, pos, null, proposed, flags, source, sourceState);
    }

    public static Change fade(Level world, BlockPos pos, BlockState before, BlockState proposed, int flags) {
        return change(Kind.FADE, world, pos, before, proposed, flags, pos, before);
    }

    public static Change moisture(Level world, BlockPos pos, BlockState before, BlockState proposed, int flags) {
        return change(Kind.MOISTURE, world, pos, before, proposed, flags, pos, before);
    }

    public static Change fadeRemoval(Level world, BlockPos pos, BlockState before) {
        if (world instanceof ServerLevel serverWorld) {
            NativeEntityExtensions.requireThread(serverWorld);
            if (!NativeNaturalBlockState.loaded(serverWorld, pos)) return new Change(false, before, null);
        }
        return fade(world, pos, before, world.getFluidState(pos).createLegacyBlock(), 3);
    }

    public static Change spread(ServerLevel world, BlockPos pos, BlockState proposed, int flags,
            BlockPos source, BlockState sourceState) {
        return change(Kind.SPREAD, world, pos, null, proposed, flags, source, sourceState);
    }

    public static Change fireSpread(ServerLevel world, BlockPos pos, BlockState proposed, int flags, BlockPos source) {
        return change(Kind.FIRE_SPREAD, world, pos, null, proposed, flags, source, null);
    }

    public static Change form(Level world, BlockPos pos, BlockState before, BlockState proposed,
            int flags, BlockPos source) {
        return change(Kind.FORM, world, pos, before, proposed, flags, source, null);
    }

    public static boolean physics(Level level, BlockPos pos, BlockState state, BlockPos source) {
        if (!enabled(level)) return true;
        ServerLevel world = (ServerLevel) level;
        if (BlockPhysicsEvent.getHandlerList().getRegisteredListeners().length == 0) {
            // No plugin can mutate the observations in this branch. Keep the loaded,
            // canonical-world and reentrant-target guards without building a snapshot.
            NativeEntityExtensions.requireThread(world);
            if (!NativeNaturalBlockState.loaded(world, pos) || (source != null && !NativeNaturalBlockState.loaded(world, source))
                    || world.getServer().getLevel(world.dimension()) != world
                    || NativeEntityExtensions.world(world).getHandle() != world
                    || world.getBlockState(pos) != state) return false;
            var active = ACTIVE.get();
            return active == null || !active.contains(new Target(world, pos));
        }
        var watch = NativeNaturalBlockState.watch(world, pos, source);
        if (watch == null || watch.before() != state) return false;
        Target key = new Target(world, pos.immutable());
        if (!enter(key)) return false;
        try {
            var facade = watch.facade();
            var event = new BlockPhysicsEvent(facade.getBlockAt(pos.getX(), pos.getY(), pos.getZ()),
                    CraftBlockData.fromData(state),
                    facade.getBlockAt(source.getX(), source.getY(), source.getZ()));
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled() && watch.unchanged();
        } finally {
            leave(key);
        }
    }

    public static boolean leavesDecay(ServerLevel world, BlockPos pos, BlockState state) {
        if (!enabled(world) || LeavesDecayEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        var watch = NativeNaturalBlockState.watch(world, pos, null);
        if (watch == null || watch.before() != state) return false;
        Target key = new Target(world, pos.immutable());
        if (!enter(key)) return false;
        try {
            var event = new LeavesDecayEvent(watch.facade().getBlockAt(pos.getX(), pos.getY(), pos.getZ()));
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled() && watch.unchanged();
        } finally {
            leave(key);
        }
    }

    private static Change change(Kind kind, Level level, BlockPos pos, BlockState expected, BlockState proposed,
            int flags, BlockPos source, BlockState sourceState) {
        if (!enabled(level)) return new Change(true, proposed, null);
        ServerLevel world = (ServerLevel) level;
        NativeEntityExtensions.requireThread(world);
        var watch = NativeNaturalBlockState.watch(world, pos, source);
        if (watch == null || expected != null && watch.before() != expected
                || sourceState != null && watch.sourceState() != sourceState) {
            return new Change(false, proposed, watch);
        }
        Target key = new Target(world, pos.immutable());
        if (!enter(key)) return new Change(false, proposed, watch);
        try {
            if (kind == Kind.FIRE_SPREAD && (!NativeNaturalBlockState.fireCurrent(world)
                    || !NativeIgnitionEvents.allow(world, pos, BlockIgniteEvent.IgniteCause.SPREAD, null, source)
                    || !watch.unchanged())) {
                return new Change(false, proposed, watch);
            }
            // An ignition listener can register a spread listener for this same change.
            var handlers = switch (kind) {
                case GROW -> BlockGrowEvent.getHandlerList();
                case FADE -> BlockFadeEvent.getHandlerList();
                case FORM -> BlockFormEvent.getHandlerList();
                case MOISTURE -> MoistureChangeEvent.getHandlerList();
                case SPREAD, FIRE_SPREAD -> BlockSpreadEvent.getHandlerList();
            };
            if (handlers.getRegisteredListeners().length == 0) {
                boolean allowed = watch.unchanged();
                if (kind == Kind.FIRE_SPREAD) allowed &= NativeNaturalBlockState.fireCurrent(world);
                return new Change(allowed, proposed, watch);
            }
            var snapshot = new CraftBlockState(world, pos, watch.before());
            snapshot.setFlag(flags);
            snapshot.setBlockData(CraftBlockData.fromData(proposed));
            var block = snapshot.getBlock();
            BlockEvent event = switch (kind) {
                case GROW -> new BlockGrowEvent(block, snapshot);
                case FADE -> new BlockFadeEvent(block, snapshot);
                case FORM -> new BlockFormEvent(block, snapshot);
                case MOISTURE -> new MoistureChangeEvent(block, snapshot);
                case SPREAD, FIRE_SPREAD -> new BlockSpreadEvent(block,
                        watch.facade().getBlockAt(source.getX(), source.getY(), source.getZ()), snapshot);
            };
            Bukkit.getPluginManager().callEvent(event);
            boolean allowed = !((Cancellable) event).isCancelled() && watch.unchanged();
            if (kind == Kind.FIRE_SPREAD) allowed &= NativeNaturalBlockState.fireCurrent(world);
            return new Change(allowed, snapshot.getHandle(), watch);
        } finally {
            leave(key);
        }
    }

    public static boolean allowBurn(Level level, BlockPos pos, BlockPos source) {
        if (!enabled(level)) return true;
        ServerLevel world = (ServerLevel) level;
        NativeEntityExtensions.requireThread(world);
        if (!NativeNaturalBlockState.fireCurrent(world)) return false;
        var watch = NativeNaturalBlockState.watch(world, pos, source);
        if (watch == null) return false;
        Target key = new Target(world, pos.immutable());
        if (!enter(key)) return false;
        try {
            if (BlockBurnEvent.getHandlerList().getRegisteredListeners().length != 0) {
                var facade = watch.facade();
                var event = new BlockBurnEvent(facade.getBlockAt(pos.getX(), pos.getY(), pos.getZ()),
                        source == null ? null : facade.getBlockAt(source.getX(), source.getY(), source.getZ()));
                Bukkit.getPluginManager().callEvent(event);
                if (event.isCancelled()) return false;
            }
            if (!watch.unchanged() || !NativeNaturalBlockState.fireCurrent(world)) return false;
            if (watch.before().getBlock() instanceof TntBlock
                    && !NativeTntEvents.allow(world, pos, TNTPrimeEvent.PrimeCause.FIRE, null, source)) return false;
            return watch.unchanged() && NativeNaturalBlockState.fireCurrent(world);
        } finally {
            leave(key);
        }
    }

    private static boolean enter(Target key) {
        Set<Target> active = ACTIVE.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE.set(active);
        }
        return active.add(key);
    }

    private static void leave(Target key) {
        Set<Target> active = ACTIVE.get();
        active.remove(key);
        if (active.isEmpty()) ACTIVE.remove();
    }
}
