package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SculkSensorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;

/** Observations used across synchronous redstone callbacks, without loading chunks. */
public final class NativeRedstoneState {
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();

    private NativeRedstoneState() { }

    public static void requireThread(Level level) {
        if (level instanceof ServerLevel world && !world.getServer().isSameThread()) {
            throw new IllegalStateException("ASYNC_REDSTONE_WRITE");
        }
    }

    public static Watch watch(Level level, BlockPos position, BlockState expected) {
        requireThread(level);
        if (!(level instanceof ServerLevel world)
                || world.getServer().getLevel(world.dimension()) != world) return null;
        BlockPos pos = position.immutable();
        LevelChunk chunk = world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null) return null;
        BlockState state = chunk.getBlockState(pos);
        if (expected != null && state != expected) return null;
        BlockEntity entity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
        if (entity != null && (entity.isRemoved() || entity.getLevel() != world)) return null;
        return new Watch(world, pos, chunk, state, entity);
    }

    public static boolean ready(Watch watch) {
        Set<Target> active = ACTIVE.get();
        return watch != null && watch.unchanged()
                && (active == null || !active.contains(new Target(watch.world, watch.pos)));
    }

    public static final class Watch {
        private final ServerLevel world;
        private final BlockPos pos;
        private final LevelChunk chunk;
        private final BlockEntity entity;
        private final BooleanSupplier contentsUnchanged;
        private BlockState state;
        private int output;
        private boolean powered;
        private boolean conditionMet;

        private Watch(ServerLevel world, BlockPos pos, LevelChunk chunk, BlockState state, BlockEntity entity) {
            this.world = world;
            this.pos = pos;
            this.chunk = chunk;
            this.state = state;
            this.entity = entity;
            this.output = entity instanceof ComparatorBlockEntity comparator ? comparator.getOutputSignal() : 0;
            this.powered = entity instanceof CommandBlockEntity command && command.isPowered();
            this.conditionMet = entity instanceof CommandBlockEntity command && command.wasConditionMet();
            this.contentsUnchanged = observeContents(entity);
        }

        public ServerLevel world() { return world; }
        public BlockPos pos() { return pos; }
        public BlockState state() { return state; }
        public BlockEntity entity() { return entity; }
        public int output() { return output; }

        private boolean current(BlockState expected) {
            return world.getServer().getLevel(world.dimension()) == world
                    && world.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) == chunk
                    && chunk.getBlockState(pos) == expected
                    && chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK) == entity
                    && (entity == null || !entity.isRemoved() && entity.getLevel() == world);
        }

        public boolean unchanged() {
            return current(state) && entityUnchanged();
        }

        public boolean written(BlockState after) {
            if (!current(after) || !entityUnchanged()) return false;
            state = after;
            return true;
        }

        private boolean entityUnchanged() {
            return contentsUnchanged.getAsBoolean()
                    && (!(entity instanceof ComparatorBlockEntity comparator) || comparator.getOutputSignal() == output)
                    && (!(entity instanceof CommandBlockEntity command)
                            || command.isPowered() == powered && command.wasConditionMet() == conditionMet);
        }

        public boolean outputWritten(int after) {
            if (!current(state) || !(entity instanceof ComparatorBlockEntity comparator)
                    || comparator.getOutputSignal() != after) return false;
            output = after;
            return true;
        }

        public boolean commandPoweredWritten(boolean after) {
            if (!current(state) || !(entity instanceof CommandBlockEntity command)
                    || command.isPowered() != after || command.wasConditionMet() != conditionMet
                    || !contentsUnchanged.getAsBoolean()) return false;
            powered = after;
            return true;
        }

        public boolean commandConditionWritten() {
            if (!current(state) || !(entity instanceof CommandBlockEntity command)
                    || command.isPowered() != powered || !contentsUnchanged.getAsBoolean()) return false;
            conditionMet = command.wasConditionMet();
            return true;
        }
    }

    private static BooleanSupplier observeContents(BlockEntity entity) {
        if (entity instanceof LecternBlockEntity lectern) {
            ItemStack book = lectern.getBook();
            ItemStack copy = book.copy();
            int page = lectern.getPage();
            int signal = lectern.getRedstoneSignal();
            return () -> lectern.getBook() == book && ItemStack.matches(copy, book)
                    && lectern.getPage() == page && lectern.getRedstoneSignal() == signal;
        }
        if (entity instanceof SculkSensorBlockEntity sensor) {
            var data = sensor.getVibrationData();
            var vibration = data.getCurrentVibration();
            int travelTime = data.getTravelTimeInTicks();
            int frequency = sensor.getLastVibrationFrequency();
            return () -> sensor.getVibrationData() == data && data.getCurrentVibration() == vibration
                    && data.getTravelTimeInTicks() == travelTime && sensor.getLastVibrationFrequency() == frequency;
        }
        if (entity instanceof CommandBlockEntity command) {
            var logic = command.getCommandBlock();
            CompoundTag saved = logic.save(new CompoundTag());
            boolean automatic = command.isAutomatic();
            var mode = command.getMode();
            return () -> command.getCommandBlock() == logic && command.isAutomatic() == automatic
                    && command.getMode() == mode && saved.equals(logic.save(new CompoundTag()));
        }
        // Other block entities use identity and the explicit output checks above.
        return () -> true;
    }

    public static Batch door(Level level, BlockPos pos, BlockState state) {
        Watch source = watch(level, pos, state);
        if (!ready(source)) return null;
        DoubleBlockHalf half = state.getValue(DoorBlock.HALF);
        Watch other = watch(level, pos.relative(half == DoubleBlockHalf.LOWER ? Direction.UP : Direction.DOWN), null);
        if (!ready(other) || other.state.getBlock() != state.getBlock()
                || other.state.getValue(DoorBlock.HALF) == half) return null;
        return new Batch(List.of(source, other));
    }

    public static Scope enter(List<Watch> watches) {
        for (Watch watch : watches) {
            if (!ready(watch)) return null;
        }
        Set<Target> active = ACTIVE.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE.set(active);
        }
        List<Target> targets = new ArrayList<>(watches.size());
        for (Watch watch : watches) {
            Target target = new Target(watch.world, watch.pos);
            targets.add(target);
            active.add(target);
        }
        return new Scope(targets);
    }

    public static final class Scope implements AutoCloseable {
        private final List<Target> targets;

        private Scope(List<Target> targets) { this.targets = targets; }

        @Override
        public void close() {
            Set<Target> active = ACTIVE.get();
            active.removeAll(targets);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }

    public static Batch tripwire(Level level, BlockPos pos, BlockState state, boolean removing,
            int distance, BlockState[] nativeLine, int changedIndex) {
        Direction facing = state.getValue(TripWireHookBlock.FACING);
        List<Watch> watches = new ArrayList<>();
        Watch source = watch(level, pos, removing ? null : state);
        if (!ready(source)) return null;
        watches.add(source);
        for (int index = 1; index <= distance; index++) {
            BlockState expected = index < distance && index != changedIndex ? nativeLine[index] : null;
            Watch segment = watch(level, pos.relative(facing, index), expected);
            if (!ready(segment)) return null;
            watches.add(segment);
        }
        if (distance > 0) {
            BlockState other = watches.get(distance).state;
            if (!other.is(Blocks.TRIPWIRE_HOOK)
                    || other.getValue(TripWireHookBlock.FACING) != facing.getOpposite()) return null;
        }
        return new Batch(watches);
    }

    public static final class Batch {
        private final List<Watch> watches;

        private Batch(List<Watch> watches) { this.watches = List.copyOf(watches); }

        public List<Watch> watches() { return watches; }

        public Watch at(BlockPos pos) {
            for (Watch watch : watches) {
                if (watch.pos.equals(pos)) return watch;
            }
            return null;
        }

        public boolean unchanged() {
            for (Watch watch : watches) {
                if (!watch.unchanged()) return false;
            }
            return true;
        }

        public boolean written(BlockPos pos, BlockState after) {
            Watch watch = at(pos);
            return watch != null && watch.written(after) && unchanged();
        }
    }
}
