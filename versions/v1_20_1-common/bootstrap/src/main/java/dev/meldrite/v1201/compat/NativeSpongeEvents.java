package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeBlockCaptureLevel.Setter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SpongeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockEntityState;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;
import org.bukkit.event.block.SpongeAbsorbEvent;

/** Runs the native traversal once against a private write view, then commits accepted actions. */
public final class NativeSpongeEvents {
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Map<Target, Scope>> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<Mutation> MUTATION = new ThreadLocal<>();

    private interface Action { }
    private record Write(BlockPos pos, BlockState state, int flags, Setter setter) implements Action { }
    private record Effect(Runnable action) implements Action { }

    private static final class Group {
        private final BlockPos candidate;
        private final Set<BlockPos> outputs = new LinkedHashSet<>();
        private final List<Action> actions = new ArrayList<>();
        private boolean absorbed;

        private Group(BlockPos candidate) {
            this.candidate = candidate.immutable();
        }
    }

    public static final class Scope implements AutoCloseable, NativeBlockCaptureLevel.Capture {
        private final Scope previous;
        final ServerLevel world;
        private final BlockPos source;
        private final NativeNaturalBlockState.Watch sourceWatch;
        private final Map<BlockPos, NativeNaturalBlockState.Watch> reads = new LinkedHashMap<>();
        private final Map<BlockPos, CompoundTag> entityData = new HashMap<>();
        private final Map<BlockPos, BlockState> states = new LinkedHashMap<>();
        private final Map<BlockPos, BlockEntity> entities = new HashMap<>();
        private final Map<BlockPos, Write> lastWrites = new HashMap<>();
        private final List<Group> groups = new ArrayList<>();
        private final NativeBlockCaptureLevel access;
        private Group group;
        private boolean entered;
        private boolean invalid;
        private boolean planning;
        private boolean closed;
        private boolean wetEligible;
        private NativeNaturalBlockState.Watch wetWatch;

        private Scope(SpongeBlock sponge, ServerLevel world, BlockPos source) {
            NativeEntityExtensions.requireThread(world);
            previous = CURRENT.get();
            this.world = world;
            this.source = source.immutable();
            if (ACTIVE.get() == null) ACTIVE.set(new HashMap<>());
            access = new NativeBlockCaptureLevel(this);
            try {
                observe(source);
                sourceWatch = reads.get(source);
                entered = !invalid && sourceWatch != null && sourceWatch.before().is(sponge);
                CURRENT.set(this);
            } catch (RuntimeException | Error failure) {
                close();
                throw failure;
            }
        }

        public boolean entered() { return entered; }

        @Override
        public ServerLevel world() { return world; }

        @Override
        public void open() {
            if (closed) throw new IllegalStateException("SPONGE_CAPTURE_CLOSED");
        }

        @Override
        public boolean remove(BlockPos pos, boolean moving, BlockState state, int flags) {
            return NativeSpongeEvents.remove(this, pos, moving, state, flags);
        }

        @Override
        public boolean destroy(BlockPos pos, boolean drop, Entity source, int depth, BlockState state, int flags) {
            return NativeSpongeEvents.destroy(this, pos, drop, source, depth, state, flags);
        }

        private void observe(BlockPos pos) {
            open();
            if (reads.containsKey(pos) || world.isOutsideBuildHeight(pos)) return;
            var watch = NativeNaturalBlockState.watch(world, pos, null);
            if (watch == null) {
                invalid = true;
                return;
            }
            Target key = new Target(world, pos.immutable());
            Scope owner = ACTIVE.get().putIfAbsent(key, this);
            if (owner != null && owner != this) {
                invalid = true;
                return;
            }
            reads.put(key.pos(), watch);
            rememberEntity(key.pos(), watch.targetEntity());
        }

        private void rememberEntity(BlockPos pos, BlockEntity entity) {
            if (entity == null) entityData.remove(pos);
            else entityData.put(pos, entity.saveWithoutMetadata().copy());
        }

        private boolean current() {
            if (!entered || invalid) return false;
            for (var entry : reads.entrySet()) {
                var watch = entry.getValue();
                if (!watch.unchanged() || watch.targetEntity() != null
                        && !watch.targetEntity().saveWithoutMetadata().equals(entityData.get(entry.getKey()))) {
                    invalid = true;
                    return false;
                }
            }
            return true;
        }

        private boolean sourceCurrent() {
            return sourceWatch != null && sourceWatch.unchanged()
                    && (sourceWatch.targetEntity() == null || sourceWatch.targetEntity().saveWithoutMetadata()
                            .equals(entityData.get(source)));
        }

        private void refresh(BlockPos pos, BlockState expected, BlockEntity previousEntity, BlockState before) {
            var watch = NativeNaturalBlockState.watch(world, pos, null);
            if (watch == null || watch.before() != expected || before.getBlock() == expected.getBlock()
                    && watch.targetEntity() != previousEntity) {
                invalid = true;
                return;
            }
            reads.put(pos.immutable(), watch);
            rememberEntity(pos, watch.targetEntity());
        }

        @Override
        public BlockState state(BlockPos pos) {
            open();
            if (planning && states.containsKey(pos)) return states.get(pos);
            BlockState state = world.getBlockState(pos);
            if (planning) observe(pos);
            return state;
        }

        @Override
        public FluidState fluid(BlockPos pos) {
            open();
            if (planning && states.containsKey(pos)) return states.get(pos).getFluidState();
            FluidState fluid = world.getFluidState(pos);
            if (planning) observe(pos);
            return fluid;
        }

        @Override
        public BlockEntity entity(BlockPos pos) {
            open();
            if (!planning) return world.getBlockEntity(pos);
            BlockState state = state(pos);
            if (entities.containsKey(pos)) return entities.get(pos);
            BlockEntity live = world.getBlockEntity(pos);
            observe(pos);
            BlockEntity copy = live == null ? null : ((CraftBlockEntityState<?>) CraftBlockState
                    .createCaptured(world, pos, state, live)).getSnapshot();
            entities.put(pos.immutable(), copy);
            return copy;
        }

        private Group group() {
            open();
            if (!planning || group == null) throw new IllegalStateException("SPONGE_CAPTURE_OUTSIDE_PREDICATE");
            return group;
        }

        @Override
        public boolean write(BlockPos pos, BlockState state, int flags, Setter setter) {
            Group group = group();
            if (world.isOutsideBuildHeight(pos)) return false;
            BlockState before = state(pos);
            BlockPos target = pos.immutable();
            Write write = new Write(target, state, flags, setter);
            group.actions.add(write);
            group.outputs.add(target);
            lastWrites.put(target, write);
            states.put(target, state);
            if (before.getBlock() != state.getBlock()) {
                entities.put(target, state.getBlock() instanceof EntityBlock provider
                        ? provider.newBlockEntity(target, state) : null);
            } else if (entities.get(target) != null) {
                entities.get(target).setBlockState(state);
            }
            return before != state;
        }

        @Override
        public void defer(Runnable effect) {
            group().actions.add(new Effect(effect));
        }

        private boolean visit(BlockPos pos, Predicate<BlockPos> original) {
            if (pos.equals(source)) return original.test(pos);
            Group previousGroup = group;
            Group candidate = new Group(pos);
            group = candidate;
            groups.add(candidate);
            try {
                candidate.absorbed = original.test(pos);
                if (candidate.absorbed || !candidate.actions.isEmpty()) candidate.outputs.add(candidate.candidate);
                return candidate.absorbed;
            } finally {
                group = previousGroup;
            }
        }

        private Map<BlockPos, CraftBlockState> snapshots() {
            Map<BlockPos, CraftBlockState> result = new LinkedHashMap<>();
            for (Group group : groups) {
                for (BlockPos pos : group.outputs) {
                    if (result.containsKey(pos)) continue;
                    observe(pos);
                    BlockState state = states.containsKey(pos) ? states.get(pos) : world.getBlockState(pos);
                    BlockEntity entity = entities.containsKey(pos) ? entities.get(pos) : world.getBlockEntity(pos);
                    CraftBlockState snapshot = (CraftBlockState) CraftBlockState.createCaptured(world, pos, state, entity);
                    Write last = lastWrites.get(pos);
                    snapshot.setFlag(last == null ? 3 : last.flags());
                    result.put(pos, snapshot);
                }
            }
            return result;
        }

        private Map<BlockPos, CraftBlockState> selected(List<org.bukkit.block.BlockState> blocks) {
            Map<BlockPos, CraftBlockState> result = new LinkedHashMap<>();
            for (var block : blocks) {
                if (!(block instanceof CraftBlockState state) || !state.isPlaced()
                        || state.getWorld() != sourceWatch.facade()) {
                    throw new IllegalArgumentException("SPONGE_EVENT_FOREIGN_BLOCK_STATE");
                }
                BlockPos pos = new BlockPos(state.getX(), state.getY(), state.getZ());
                if (world.isOutsideBuildHeight(pos) || !world.hasChunkAt(pos)) {
                    throw new IllegalArgumentException("SPONGE_EVENT_UNLOADED_BLOCK_STATE " + pos);
                }
                if (result.putIfAbsent(pos, state) != null) {
                    throw new IllegalArgumentException("SPONGE_EVENT_DUPLICATE_BLOCK_STATE " + pos);
                }
                // Added list entries are plugin-directed writes and acquire their observation after the callback.
                observe(pos);
            }
            return result;
        }

        private boolean apply(BlockPos pos, BlockState state, int flags, Setter setter, CraftBlockState snapshot) {
            BlockState before = world.getBlockState(pos);
            BlockEntity entity = world.getBlockEntity(pos);
            CompoundTag previousData = entityData.get(pos);
            boolean result = setter.set(state, flags);
            if (world.getBlockState(pos) != state) {
                invalid = true;
                return false;
            }
            BlockEntity live = world.getBlockEntity(pos);
            if (before.getBlock() == state.getBlock() && (live != entity || live != null
                    && !live.saveWithoutMetadata().equals(previousData))) {
                invalid = true;
                return false;
            }
            if (snapshot instanceof CraftBlockEntityState<?> tile && tile.getSnapshot().getType().isValid(state)
                    && !tile.getSnapshotNBT().equals(previousData)) {
                if (live == null || live.getClass() != tile.getSnapshot().getClass()) {
                    invalid = true;
                    return false;
                }
                if (!tile.update(true, true) || world.getBlockEntity(pos) != live) {
                    invalid = true;
                    return false;
                }
            }
            refresh(pos, state, entity, before);
            return result || before == state;
        }

        private boolean finish(boolean nativeResult) {
            if (!current()) return false;
            Map<BlockPos, CraftBlockState> proposed = snapshots();
            if (proposed.isEmpty() || !current()) return false;
            var event = new SpongeAbsorbEvent(sourceWatch.facade().getBlockAt(
                    source.getX(), source.getY(), source.getZ()), new ArrayList<>(proposed.values()));
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !current()) return false;
            Map<BlockPos, CraftBlockState> accepted = selected(event.getBlocks());
            if (accepted.isEmpty() || !current()) return false;
            boolean absorbed = false;
            Set<BlockPos> applied = new LinkedHashSet<>();
            for (Group group : groups) {
                // A multi-position pickup is one native action, so deleting one output omits the whole group.
                if (group.outputs.isEmpty() || !accepted.keySet().containsAll(group.outputs)) continue;
                if (!current()) break;
                for (Action action : group.actions) {
                    if (!current()) break;
                    if (action instanceof Write write) {
                        CraftBlockState snapshot = lastWrites.get(write.pos()) == write ? accepted.get(write.pos()) : null;
                        if (apply(write.pos(), snapshot == null ? write.state() : snapshot.getHandle(),
                                snapshot == null ? write.flags() : snapshot.getFlag(), write.setter(), snapshot)) {
                            absorbed |= group.absorbed;
                        }
                        if (snapshot != null) applied.add(write.pos());
                    } else {
                        ((Effect) action).action().run();
                    }
                }
                if (!current()) break;
                for (BlockPos pos : group.outputs) {
                    if (lastWrites.containsKey(pos) || !applied.add(pos)) continue;
                    CraftBlockState snapshot = accepted.get(pos);
                    if (snapshot.getHandle() != world.getBlockState(pos) || snapshot instanceof CraftBlockEntityState<?>) {
                        apply(pos, snapshot.getHandle(), snapshot.getFlag(),
                                (state, flags) -> world.setBlock(pos, state, flags), snapshot);
                    }
                }
                if (current()) absorbed |= group.absorbed;
            }
            // Plugins may append snapshots. These writes follow the accepted native action sequence.
            for (var entry : accepted.entrySet()) {
                if (!current()) break;
                if (proposed.containsKey(entry.getKey()) || applied.contains(entry.getKey())) continue;
                BlockPos pos = entry.getKey();
                CraftBlockState snapshot = entry.getValue();
                apply(pos, snapshot.getHandle(), snapshot.getFlag(),
                        (state, flags) -> world.setBlock(pos, state, flags), snapshot);
            }
            wetEligible = nativeResult && absorbed && sourceCurrent();
            return wetEligible;
        }

        @Override
        public void close() {
            closed = true;
            Map<Target, Scope> active = ACTIVE.get();
            if (active != null) {
                active.entrySet().removeIf(entry -> entry.getValue() == this);
                if (active.isEmpty()) ACTIVE.remove();
            }
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    private NativeSpongeEvents() { }

    public static Scope begin(SpongeBlock sponge, ServerLevel world, BlockPos pos) {
        return new Scope(sponge, world, pos);
    }

    private static Scope scope(LevelAccessor world) {
        Scope scope = CURRENT.get();
        return scope != null && scope.world == world ? scope : null;
    }

    public static LevelAccessor view(LevelAccessor world) {
        Scope scope = scope(world);
        return scope != null && scope.planning ? scope.access : world;
    }

    public static boolean absorb(SpongeBlock sponge, Level world, BlockPos pos, Operation<Boolean> original) {
        Scope scope = scope(world);
        if (scope == null || !scope.source.equals(pos)) return original.call(sponge, world, pos);
        boolean result;
        scope.planning = true;
        try {
            result = original.call(sponge, world, pos);
        } finally {
            scope.planning = false;
        }
        return scope.finish(result);
    }

    public static int traverse(BlockPos pos, int depth, int count,
            BiConsumer<BlockPos, Consumer<BlockPos>> neighbors, Predicate<BlockPos> predicate, Operation<Integer> original) {
        Scope scope = CURRENT.get();
        if (scope == null || !scope.planning || !scope.source.equals(pos)) {
            return original.call(pos, depth, count, neighbors, predicate);
        }
        return original.call(pos, depth, count, neighbors,
                (Predicate<BlockPos>) candidate -> scope.visit(candidate, predicate));
    }

    public static BlockState state(Level world, BlockPos pos, Operation<BlockState> original) {
        Scope scope = scope(world);
        if (scope == null || !scope.planning) return original.call(world, pos);
        if (scope.states.containsKey(pos)) return scope.states.get(pos);
        BlockState state = original.call(world, pos);
        scope.observe(pos);
        return state;
    }

    public static FluidState fluid(Level world, BlockPos pos, Operation<FluidState> original) {
        Scope scope = scope(world);
        if (scope == null || !scope.planning) return original.call(world, pos);
        if (scope.states.containsKey(pos)) return scope.states.get(pos).getFluidState();
        FluidState fluid = original.call(world, pos);
        scope.observe(pos);
        return fluid;
    }

    public static BlockEntity entity(Level world, BlockPos pos, Operation<BlockEntity> original) {
        Scope scope = scope(world);
        return scope != null && scope.planning ? scope.entity(pos) : original.call(world, pos);
    }

    public static ItemStack pickup(BucketPickup pickup, LevelAccessor world, BlockPos pos, BlockState state,
            Operation<ItemStack> original) {
        return original.call(pickup, view(world), pos, state);
    }

    public static boolean write(Level world, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        Scope scope = scope(world);
        if (scope == null || !scope.planning) return original.call(world, pos, state, flags);
        BlockPos target = pos.immutable();
        return scope.write(target, state, flags, (accepted, acceptedFlags) -> original.call(world, target, accepted, acceptedFlags));
    }

    public static void drops(BlockState state, LevelAccessor world, BlockPos pos, BlockEntity entity,
            Operation<Void> original) {
        Scope scope = scope(world);
        if (scope == null || !scope.planning) {
            original.call(state, world, pos, entity);
            return;
        }
        BlockPos target = pos.immutable();
        scope.defer(() -> original.call(state, world, target, entity));
    }

    public static boolean wet(Level world, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        Scope scope = scope(world);
        if (scope == null) return original.call(world, pos, state, flags);
        if (!scope.wetEligible || !scope.source.equals(pos) || !scope.sourceCurrent()) return false;
        boolean result = original.call(world, pos, state, flags);
        if (result && world.getBlockState(pos) == state) {
            scope.wetWatch = NativeNaturalBlockState.watch(scope.world, pos, null);
        }
        return result;
    }

    public static boolean wetEffect(Level world, BlockPos pos) {
        Scope scope = scope(world);
        return scope == null || scope.source.equals(pos) && scope.wetWatch != null && scope.wetWatch.unchanged();
    }

    private static final class Mutation {
        private final Scope scope;
        private final BlockPos pos;
        private final BlockState state;
        private final int flags;
        private int depth;
        private boolean consumed;

        private Mutation(Scope scope, BlockPos pos, BlockState state, int flags) {
            this.scope = scope;
            this.pos = pos;
            this.state = state;
            this.flags = flags;
        }
    }

    static boolean remove(Scope scope, BlockPos pos, boolean moving, BlockState state, int flags) {
        Mutation previous = MUTATION.get();
        MUTATION.set(new Mutation(scope, pos, state, flags));
        try {
            return scope.world.removeBlock(pos, moving);
        } finally {
            if (previous == null) MUTATION.remove(); else MUTATION.set(previous);
        }
    }

    static boolean destroy(Scope scope, BlockPos pos, boolean drop, Entity source, int depth, BlockState state, int flags) {
        Mutation previous = MUTATION.get();
        MUTATION.set(new Mutation(scope, pos, state, flags));
        try {
            return scope.world.destroyBlock(pos, drop, source, depth);
        } finally {
            if (previous == null) MUTATION.remove(); else MUTATION.set(previous);
        }
    }

    public static boolean removalCall(Level world, BlockPos pos, boolean moving, Operation<Boolean> original) {
        Mutation mutation = MUTATION.get();
        if (mutation == null || mutation.scope.world != world) return original.call(pos, moving);
        mutation.depth++;
        try {
            return original.call(pos, moving);
        } finally {
            mutation.depth--;
        }
    }

    public static boolean destructionCall(Level world, BlockPos pos, boolean drop, Entity source, int depth,
            Operation<Boolean> original) {
        Mutation mutation = MUTATION.get();
        if (mutation == null || mutation.scope.world != world) return original.call(pos, drop, source, depth);
        mutation.depth++;
        try {
            return original.call(pos, drop, source, depth);
        } finally {
            mutation.depth--;
        }
    }

    private static Mutation mutation(Level world, BlockPos pos) {
        Mutation mutation = MUTATION.get();
        if (mutation == null || mutation.scope.world != world || !mutation.pos.equals(pos)
                || mutation.depth != 1 || mutation.consumed) return null;
        mutation.consumed = true;
        return mutation;
    }

    public static boolean removalWrite(Level world, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        Mutation mutation = mutation(world, pos);
        if (mutation == null) return original.call(world, pos, state, flags);
        return mutation.scope.current() && original.call(world, pos, mutation.state, mutation.flags);
    }

    public static boolean destructionWrite(Level world, BlockPos pos, BlockState state, int flags, int depth,
            Operation<Boolean> original) {
        Mutation mutation = mutation(world, pos);
        if (mutation == null) return original.call(world, pos, state, flags, depth);
        return mutation.scope.current() && original.call(world, pos, mutation.state, mutation.flags, depth);
    }
}
