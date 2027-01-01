package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;

/** State observations and single-call scopes used only by natural block events. */
public final class NativeNaturalBlockState {
    private static final ThreadLocal<Removal> REMOVAL = new ThreadLocal<>();
    private static final ThreadLocal<FireTick> FIRE_TICK = new ThreadLocal<>();

    private NativeNaturalBlockState() { }

    public static boolean loaded(ServerLevel world, BlockPos pos) {
        return !world.isOutsideBuildHeight(pos) && world.hasChunkAt(pos);
    }

    public static boolean matches(Level level, BlockPos pos, BlockState expected) {
        if (!(level instanceof ServerLevel world)) return level.getBlockState(pos) == expected;
        NativeEntityExtensions.requireThread(world);
        return loaded(world, pos) && world.getBlockState(pos) == expected;
    }

    public record Watch(ServerLevel world, CraftWorld facade, BlockPos target, BlockState before,
            BlockEntity targetEntity, BlockPos source, BlockState sourceState, BlockEntity sourceEntity) {
        private boolean live() {
            NativeEntityExtensions.requireThread(world);
            return facade.getHandle() == world && world.getServer().getLevel(world.dimension()) == world
                    && loaded(world, target) && (source == null || loaded(world, source));
        }

        public boolean sourceUnchanged() {
            return live() && (source == null || world.getBlockState(source) == sourceState
                    && world.getBlockEntity(source) == sourceEntity);
        }

        public boolean targetUnchanged() {
            return live() && world.getBlockState(target) == before
                    && world.getBlockEntity(target) == targetEntity;
        }

        public boolean unchanged() {
            return (source == null || sourceUnchanged()) && targetUnchanged();
        }

        public boolean applied(BlockState accepted) {
            return live() && world.getBlockState(target) == accepted
                    && (source == null || target.equals(source) || sourceUnchanged());
        }
    }

    /** An unloaded target has no observation and must be rejected by the caller. */
    public static Watch watch(ServerLevel world, BlockPos target, BlockPos source) {
        NativeEntityExtensions.requireThread(world);
        if (!loaded(world, target) || source != null && !loaded(world, source)) return null;
        return new Watch(world, NativeEntityExtensions.world(world), target.immutable(), world.getBlockState(target),
                world.getBlockEntity(target), source == null ? null : source.immutable(),
                source == null ? null : world.getBlockState(source),
                source == null ? null : world.getBlockEntity(source));
    }

    private static final class Removal {
        private final Level world;
        private final BlockPos pos;
        private final BlockState state;
        private boolean consumed;

        private Removal(Level world, BlockPos pos, BlockState state) {
            this.world = world;
            this.pos = pos.immutable();
            this.state = state;
        }
    }

    /** Retains native removeBlock overrides and their setBlock flags. */
    public static boolean remove(Level world, BlockPos pos, boolean moving, BlockState state,
            Operation<Boolean> original) {
        Removal previous = REMOVAL.get();
        REMOVAL.set(new Removal(world, pos, state));
        try {
            return original.call(world, pos, moving);
        } finally {
            if (previous == null) REMOVAL.remove(); else REMOVAL.set(previous);
        }
    }

    public static BlockState removalState(Level world, BlockPos pos, BlockState nativeState) {
        Removal removal = REMOVAL.get();
        if (removal == null || removal.consumed || removal.world != world || !removal.pos.equals(pos)) {
            return nativeState;
        }
        removal.consumed = true;
        return removal.state;
    }

    public static final class FireTick implements AutoCloseable {
        private final FireTick previous;
        private final Watch initial;
        private BlockState expected;

        private FireTick(ServerLevel world, BlockPos pos, BlockState state) {
            previous = FIRE_TICK.get();
            initial = watch(world, pos, pos);
            expected = state;
            FIRE_TICK.set(this);
        }

        private boolean current() {
            return initial != null && initial.live() && initial.world().getBlockState(initial.target()) == expected
                    && initial.world().getBlockEntity(initial.target()) == initial.targetEntity();
        }

        @Override
        public void close() {
            if (previous == null) FIRE_TICK.remove(); else FIRE_TICK.set(previous);
        }
    }

    public static FireTick beginFireTick(ServerLevel world, BlockPos pos, BlockState state) {
        return new FireTick(world, pos, state);
    }

    public static boolean fireCurrent(Level world) {
        FireTick tick = FIRE_TICK.get();
        if (tick == null) return true;
        if (tick.initial != null && tick.initial.world() != world) return true;
        return tick.current();
    }

    /** A direct Mod invocation outside tick has no enclosing fire source. */
    public static BlockPos fireSource(Level world) {
        FireTick tick = FIRE_TICK.get();
        return tick != null && tick.initial != null && tick.initial.world() == world ? tick.initial.target() : null;
    }

    public static void fireWritten(Level world, BlockPos pos, BlockState state) {
        FireTick tick = FIRE_TICK.get();
        if (tick != null && tick.initial != null && tick.initial.world() == world && tick.initial.target().equals(pos)) {
            tick.expected = state;
        }
    }
}
