package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Decisions around the native chorus algorithm, including its earlier stem write. */
public final class NativeChorusEvents {
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Map<Target, Scope>> ACTIVE = new ThreadLocal<>();

    private NativeChorusEvents() { }

    public static final class Scope implements AutoCloseable {
        private final Scope previous;
        private final ServerLevel world;
        private final ChorusFlowerBlock flower;
        private final BlockPos source;
        private final Map<BlockPos, NativeNaturalBlockState.Watch> reads = new LinkedHashMap<>();
        private final Map<BlockPos, NativeNaturalBlockEvents.Change> decisions = new HashMap<>();
        private final Map<BlockPos, Boolean> attempted = new HashMap<>();
        private boolean entered;
        private boolean invalid;
        private boolean stemWritten;
        private int branchesWritten;
        private Frame frame;

        private Scope(ChorusFlowerBlock flower, ServerLevel world, BlockPos source, BlockState state) {
            NativeEntityExtensions.requireThread(world);
            this.previous = CURRENT.get();
            this.flower = flower;
            this.world = world;
            this.source = source.immutable();
            Map<Target, Scope> active = ACTIVE.get();
            if (active == null) {
                active = new HashMap<>();
                ACTIVE.set(active);
            }
            try {
                entered = active.putIfAbsent(new Target(world, this.source), this) == null;
                if (entered) {
                    observe(source);
                    entered = !invalid && world.getBlockState(source) == state && state.is(flower);
                }
                CURRENT.set(this);
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        public boolean entered() { return entered; }

        private void observe(BlockPos pos) {
            if (reads.containsKey(pos) || invalid) return;
            var watch = NativeNaturalBlockState.watch(world, pos, null);
            if (watch == null) {
                invalid = true;
                return;
            }
            Target target = new Target(world, pos.immutable());
            Scope owner = ACTIVE.get().putIfAbsent(target, this);
            if (owner != null && owner != this) {
                invalid = true;
                return;
            }
            reads.put(target.pos(), watch);
        }

        private boolean current() {
            if (!entered || invalid) return false;
            for (var watch : reads.values()) {
                if (!watch.unchanged()) {
                    invalid = true;
                    return false;
                }
            }
            return true;
        }

        private void written(BlockPos pos, BlockState accepted) {
            if (world.getBlockState(pos) != accepted) {
                invalid = true;
                return;
            }
            var watch = NativeNaturalBlockState.watch(world, pos, null);
            if (watch == null) invalid = true;
            else reads.put(pos.immutable(), watch);
        }

        private NativeNaturalBlockEvents.Change prepare(BlockPos target, int age) {
            observe(target);
            if (!current()) return null;
            if (decisions.containsKey(target)) return decisions.get(target);
            var proposed = flower.defaultBlockState().setValue(ChorusFlowerBlock.AGE, age);
            var change = NativeNaturalBlockEvents.spread(world, target, proposed, 2,
                    source, reads.get(source).before());
            decisions.put(target.immutable(), change);
            return change;
        }

        @Override
        public void close() {
            Map<Target, Scope> active = ACTIVE.get();
            if (active != null) {
                active.entrySet().removeIf(entry -> entry.getValue() == this);
                if (active.isEmpty()) ACTIVE.remove();
            }
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    private static final class Frame {
        private final BlockPos target;
        private final boolean dead;
        private final NativeNaturalBlockEvents.Change change;
        private boolean applied;

        private Frame(BlockPos target, boolean dead, NativeNaturalBlockEvents.Change change) {
            this.target = target.immutable();
            this.dead = dead;
            this.change = change;
        }
    }

    public static Scope begin(ChorusFlowerBlock flower, ServerLevel world, BlockPos pos, BlockState state) {
        return new Scope(flower, world, pos, state);
    }

    private static Scope scope(Level world) {
        Scope scope = CURRENT.get();
        return scope != null && scope.world == world ? scope : null;
    }

    public static void observed(Level world, BlockPos pos) {
        Scope scope = scope(world);
        if (scope != null) scope.observe(pos);
    }

    public static void placementReads(Level world, BlockPos pos) {
        Scope scope = scope(world);
        if (scope == null) return;
        scope.observe(pos);
        for (Direction direction : Direction.values()) scope.observe(pos.relative(direction));
    }

    /** Called only after the native horizontal candidate's final empty-neighbor check. */
    public static boolean branch(Level world, BlockPos target) {
        Scope scope = scope(world);
        if (scope == null) return true;
        int age = scope.reads.get(scope.source).before().getValue(ChorusFlowerBlock.AGE) + 1;
        var change = scope.prepare(target, age);
        return change != null && change.unchanged() && scope.current()
                && !scope.attempted.containsKey(target);
    }

    public static boolean stem(ServerLevel world, BlockPos pos, BlockState proposed, int flags,
            boolean upwards, Operation<Boolean> original) {
        Scope scope = scope(world);
        if (scope == null) return original.call(world, pos, proposed, flags);
        if (!scope.source.equals(pos) || !scope.current()) return false;
        if (upwards) {
            int age = scope.reads.get(pos).before().getValue(ChorusFlowerBlock.AGE);
            var change = scope.prepare(pos.above(), age);
            if (change == null || !change.unchanged() || !scope.current()) return false;
        } else if (scope.branchesWritten == 0) {
            return false;
        }
        boolean result = original.call(world, pos, proposed, flags);
        if (result) {
            scope.written(pos, proposed);
            scope.stemWritten = !scope.invalid;
        } else {
            scope.invalid = true;
        }
        return result;
    }

    /** Native placement methods, including Mod injections, run once for an accepted placement. */
    public static void flower(Level world, BlockPos target, boolean dead, Runnable original) {
        Scope scope = scope(world);
        if (scope == null) {
            original.run();
            return;
        }
        if (!scope.current()) return;
        var change = dead ? NativeNaturalBlockEvents.grow(world, target, scope.reads.get(target).before(),
                scope.flower.defaultBlockState().setValue(ChorusFlowerBlock.AGE, 5), 2) : scope.decisions.get(target);
        if (change == null || !change.allowed() || !scope.current()
                || !dead && (scope.attempted.containsKey(target)
                        || target.equals(scope.source.above()) && !scope.stemWritten)) return;
        Frame previous = scope.frame;
        scope.frame = new Frame(target, dead, change);
        if (!dead) scope.attempted.put(target.immutable(), true);
        try {
            original.run();
        } finally {
            scope.frame = previous;
        }
    }

    public static boolean writeFlower(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original) {
        Scope scope = scope(world);
        if (scope == null || scope.frame == null) return original.call(world, pos, proposed, flags);
        Frame frame = scope.frame;
        if (!frame.target.equals(pos) || !scope.current()) return false;
        var change = frame.change;
        if (change == null || !change.allowed() || !scope.current()) return false;
        // Upward placement follows the stem write, so the event's original source watch has advanced.
        if (change.observation() != null && !change.observation().targetUnchanged()) return false;
        BlockState expectedStem = scope.reads.get(scope.source).before();
        boolean upward = !frame.dead && scope.stemWritten && pos.equals(scope.source.above());
        if (upward && expectedStem.hasProperty(ChorusPlantBlock.UP)) {
            boolean connected = change.state().is(expectedStem.getBlock()) || change.state().is(Blocks.CHORUS_FLOWER);
            expectedStem = expectedStem.setValue(ChorusPlantBlock.UP, connected);
        }
        boolean written = original.call(world, pos, change.state(), flags);
        if (!written) return false;
        scope.written(pos, change.state());
        if (upward) {
            var sourceWatch = scope.reads.get(scope.source);
            if (world.getBlockEntity(scope.source) != sourceWatch.targetEntity()) scope.invalid = true;
            scope.written(scope.source, expectedStem);
        }
        frame.applied = scope.current();
        if (frame.applied && !frame.dead) scope.branchesWritten++;
        return written;
    }

    public static boolean effect(Level world, BlockPos pos) {
        Scope scope = scope(world);
        return scope == null || scope.frame != null && scope.frame.target.equals(pos)
                && scope.frame.applied && scope.current();
    }
}
