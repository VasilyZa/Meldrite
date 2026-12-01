package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.BlockHitResult;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Bucket callbacks at the native pickup and final fluid placement boundaries. */
public final class NativeBucketEvents {
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private NativeBucketEvents() { }

    public static final class Scope implements AutoCloseable {
        private final Scope previous;
        private final ServerPlayer player;
        private final ServerLevel world;
        private final InteractionHand hand;
        private final ItemStack held;
        private final CompoundTag heldData;
        private final boolean entered;
        private BlockHitResult hit;
        private ItemStack fillResult;
        private ItemStack emptyResult;
        private boolean closed;

        private Scope(ServerPlayer player, InteractionHand hand) {
            NativeEntityExtensions.requireThread(player);
            previous = CURRENT.get();
            this.player = player;
            this.world = player.serverLevel();
            this.hand = hand;
            held = player.getItemInHand(hand);
            heldData = held.save(new CompoundTag()).copy();
            boolean nested = false;
            for (Scope scope = previous; scope != null; scope = scope.previous) nested |= scope.player == player;
            entered = !nested;
            CURRENT.set(this);
        }

        public boolean entered() { return entered; }

        private boolean current() {
            return entered && !closed && CURRENT.get() == this && !player.isRemoved() && player.isAlive()
                    && player.level() == world && player.getItemInHand(hand) == held
                    && heldData.equals(held.save(new CompoundTag()));
        }

        private org.bukkit.block.Block block(BlockPos pos) {
            return NativeEntityExtensions.world(world).getBlockAt(pos.getX(), pos.getY(), pos.getZ());
        }

        private EquipmentSlot slot() {
            return hand == InteractionHand.MAIN_HAND ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
        }

        private org.bukkit.entity.Player facade() {
            return (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player);
        }

        private void resync(BlockPos pos) {
            NativePlayerInteractionEvents.resync(player, pos, hit.getDirection());
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    public static Scope begin(Level world, Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer serverPlayer) || player.level() != world
                || !NativeEntityExtensions.eventsAvailable()
                || PlayerBucketFillEvent.getHandlerList().getRegisteredListeners().length == 0
                && PlayerBucketEmptyEvent.getHandlerList().getRegisteredListeners().length == 0) return null;
        return new Scope(serverPlayer, hand);
    }

    public static void hit(Level world, Player player, BlockHitResult hit) {
        Scope scope = CURRENT.get();
        if (scope != null && scope.player == player && scope.world == world) scope.hit = hit;
    }

    public static ItemStack pickup(BucketPickup pickup, LevelAccessor level, BlockPos pos, BlockState state,
            Operation<ItemStack> original) {
        Scope scope = CURRENT.get();
        if (scope == null || scope.world != level || scope.hit == null
                || PlayerBucketFillEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return original.call(pickup, level, pos, state);
        }
        if (!scope.current()) return ItemStack.EMPTY;
        try (Pickup capture = new Pickup(scope)) {
            if (capture.state(pos) != state || !capture.current()) return ItemStack.EMPTY;
            ItemStack result = original.call(pickup, capture.view, pos, state);
            if (result.isEmpty() || !capture.current()) return ItemStack.EMPTY;
            var event = new PlayerBucketFillEvent(scope.facade(), scope.block(pos),
                    scope.block(scope.hit.getBlockPos()), CraftBlock.notchToBlockFace(scope.hit.getDirection()),
                    CraftItemStack.asBukkitCopy(scope.held).getType(), CraftItemStack.asBukkitCopy(result), scope.slot());
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !capture.current()) {
                scope.resync(pos);
                return ItemStack.EMPTY;
            }
            ItemStack selected = CraftItemStack.asNMSCopy(event.getItemStack());
            capture.commit();
            scope.fillResult = selected;
            return result;
        }
    }

    /** Called only after native placement eligibility and recursive target selection. */
    public static boolean empty(Player player, Level level, BlockPos pos) {
        Scope scope = CURRENT.get();
        if (scope == null || scope.player != player || scope.world != level || scope.hit == null
                || PlayerBucketEmptyEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        var target = NativeNaturalBlockState.watch(scope.world, pos, scope.hit.getBlockPos());
        if (!scope.current() || target == null) return false;
        CompoundTag targetData = data(target.targetEntity());
        CompoundTag sourceData = data(target.sourceEntity());
        var event = new PlayerBucketEmptyEvent(scope.facade(), scope.block(pos),
                scope.block(scope.hit.getBlockPos()), CraftBlock.notchToBlockFace(scope.hit.getDirection()),
                CraftItemStack.asBukkitCopy(scope.held).getType(),
                CraftItemStack.asBukkitCopy(BucketItem.getEmptySuccessItem(scope.held, player)), scope.slot());
        Bukkit.getPluginManager().callEvent(event);
        ItemStack selected = CraftItemStack.asNMSCopy(event.getItemStack());
        if (event.isCancelled() || !scope.current() || !target.unchanged()
                || !java.util.Objects.equals(targetData, data(target.targetEntity()))
                || !java.util.Objects.equals(sourceData, data(target.sourceEntity()))) {
            scope.resync(pos);
            return false;
        }
        scope.emptyResult = selected;
        return true;
    }

    public static ItemStack emptyResult(ItemStack held, Player player, ItemStack nativeResult) {
        Scope scope = CURRENT.get();
        return scope != null && scope.player == player && scope.held == held && scope.emptyResult != null
                ? scope.emptyResult : nativeResult;
    }

    public static ItemStack fillResult(ItemStack held, Player player, ItemStack nativeResult) {
        Scope scope = CURRENT.get();
        return scope != null && scope.player == player && scope.held == held && scope.fillResult != null
                ? scope.fillResult : nativeResult;
    }

    private static CompoundTag data(BlockEntity entity) {
        return entity == null ? null : entity.saveWithFullMetadata().copy();
    }

    private record Observation(NativeNaturalBlockState.Watch watch, CompoundTag data) {
        boolean current() {
            return watch.unchanged() && java.util.Objects.equals(data, NativeBucketEvents.data(watch.targetEntity()));
        }
    }

    private interface Action { }
    private record Write(BlockPos pos, BlockState state, int flags, NativeBlockCaptureLevel.Setter setter)
            implements Action { }
    private record Effect(Runnable action) implements Action { }

    /** The supplied LevelAccessor records writes, tile data and effects during one pickup invocation. */
    private static final class Pickup implements AutoCloseable, NativeBlockCaptureLevel.Capture {
        private final Scope scope;
        private final NativeBlockCaptureLevel view;
        private final Map<BlockPos, Observation> initial = new LinkedHashMap<>();
        private final Map<BlockPos, Observation> expected = new LinkedHashMap<>();
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final Map<BlockPos, BlockEntity> entities = new LinkedHashMap<>();
        private final List<Action> actions = new ArrayList<>();
        private final List<BlockPos> changed = new ArrayList<>();
        private boolean invalid;
        private boolean closed;

        private Pickup(Scope scope) {
            this.scope = scope;
            view = new NativeBlockCaptureLevel(this);
            observe(scope.hit.getBlockPos());
        }

        @Override
        public ServerLevel world() { return scope.world; }

        @Override
        public void open() {
            if (closed) throw new IllegalStateException("BUCKET_CAPTURE_CLOSED");
        }

        private Observation observation(BlockPos pos) {
            var watch = NativeNaturalBlockState.watch(world(), pos, null);
            return watch == null ? null : new Observation(watch, data(watch.targetEntity()));
        }

        private void observe(BlockPos pos) {
            open();
            if (initial.containsKey(pos)) return;
            var observed = observation(pos);
            if (observed == null) invalid = true;
            else {
                initial.put(pos.immutable(), observed);
                expected.put(pos.immutable(), observed);
            }
        }

        private boolean current() {
            open();
            return !invalid && scope.current() && expected.values().stream().allMatch(Observation::current);
        }

        @Override
        public BlockState state(BlockPos pos) {
            observe(pos);
            return states.getOrDefault(pos, world().getBlockState(pos));
        }

        @Override
        public FluidState fluid(BlockPos pos) {
            observe(pos);
            BlockState state = states.get(pos);
            return state == null ? world().getFluidState(pos) : state.getFluidState();
        }

        @Override
        public BlockEntity entity(BlockPos pos) {
            BlockState state = state(pos);
            if (!entities.containsKey(pos)) {
                BlockEntity live = world().getBlockEntity(pos);
                BlockEntity copy = live == null ? null : BlockEntity.loadStatic(pos, state, data(live));
                if (live != null && (copy == null || copy.getClass() != live.getClass())) {
                    throw new IllegalStateException("BUCKET_BLOCK_ENTITY_SNAPSHOT_FAILED " + pos);
                }
                entities.put(pos.immutable(), copy);
            }
            return entities.get(pos);
        }

        @Override
        public boolean write(BlockPos pos, BlockState state, int flags, NativeBlockCaptureLevel.Setter setter) {
            if (world().isOutsideBuildHeight(pos)) return false;
            BlockState before = state(pos);
            if (invalid) return false;
            BlockPos target = pos.immutable();
            actions.add(new Write(target, state, flags, setter));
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
        public boolean remove(BlockPos pos, boolean moving, BlockState state, int flags) {
            return world().removeBlock(pos, moving);
        }

        @Override
        public boolean destroy(BlockPos pos, boolean drop, Entity source, int depth, BlockState state, int flags) {
            return world().destroyBlock(pos, drop, source, depth);
        }

        @Override
        public void defer(Runnable effect) {
            open();
            actions.add(new Effect(effect));
        }

        private void requireCurrent() {
            if (!current()) throw new IllegalStateException("BUCKET_CAPTURE_CHANGED_DURING_COMMIT");
        }

        private void refresh(BlockPos pos) {
            Observation observation = observation(pos);
            if (observation == null) throw new IllegalStateException("BUCKET_CAPTURE_TARGET_UNLOADED " + pos);
            expected.put(pos, observation);
        }

        private void commit() {
            requireCurrent();
            try {
                for (Action action : actions) {
                    requireCurrent();
                    if (action instanceof Write write) {
                        changed.add(write.pos());
                        write.setter().set(write.state(), write.flags());
                        if (world().getBlockState(write.pos()) != write.state()) {
                            throw new IllegalStateException("BUCKET_CAPTURE_WRITE_REJECTED " + write.pos());
                        }
                        refresh(write.pos());
                    } else {
                        ((Effect) action).action().run();
                    }
                }
                for (var entry : entities.entrySet()) {
                    BlockPos pos = entry.getKey();
                    BlockEntity copy = entry.getValue();
                    if (copy == null || java.util.Objects.equals(data(copy), initial.get(pos).data())) continue;
                    requireCurrent();
                    BlockEntity live = world().getBlockEntity(pos);
                    if (live == null || live.getClass() != copy.getClass()) {
                        throw new IllegalStateException("BUCKET_CAPTURE_TILE_CHANGED " + pos);
                    }
                    changed.add(pos);
                    live.load(data(copy));
                    live.setChanged();
                    refresh(pos);
                }
                requireCurrent();
            } catch (RuntimeException | Error failure) {
                rollback(failure);
                throw failure;
            }
        }

        private void rollback(Throwable failure) {
            var restored = new java.util.HashSet<BlockPos>();
            for (int i = changed.size() - 1; i >= 0; --i) {
                BlockPos pos = changed.get(i);
                if (!restored.add(pos)) continue;
                try {
                    Observation after = expected.get(pos);
                    if (after == null || !after.current()) {
                        throw new IllegalStateException("BUCKET_CAPTURE_ROLLBACK_CONFLICT " + pos);
                    }
                    Observation before = initial.get(pos);
                    BlockState state = before.watch().before();
                    if (!world().setBlock(pos, state, 3) && world().getBlockState(pos) != state) {
                        throw new IllegalStateException("BUCKET_CAPTURE_ROLLBACK_REJECTED " + pos);
                    }
                    if (before.data() != null) {
                        BlockEntity live = world().getBlockEntity(pos);
                        if (live == null || live.getClass() != before.watch().targetEntity().getClass()) {
                            throw new IllegalStateException("BUCKET_CAPTURE_ROLLBACK_TILE_CHANGED " + pos);
                        }
                        live.load(before.data().copy());
                        live.setChanged();
                    }
                } catch (RuntimeException | Error recovery) {
                    if (recovery != failure) failure.addSuppressed(recovery);
                }
            }
        }

        @Override
        public void close() {
            closed = true;
        }
    }
}
