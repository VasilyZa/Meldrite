package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.level.material.PushReaction;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock;
import org.bukkit.event.block.BlockPistonEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;

/** Plans before the first piston write and commits through the original native methods. */
public final class NativePistonEvents {
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();

    private NativePistonEvents() { }

    public static boolean enabled(Level world) {
        return world instanceof ServerLevel && NativeEntityExtensions.eventsAvailable();
    }

    public static Scope begin(PistonBaseBlock piston, ServerLevel world, BlockPos pos, BlockState state,
            int type, int data, boolean sticky) {
        NativeEntityExtensions.requireThread(world);
        return new Scope(piston, world, pos, state, type, data, sticky);
    }

    private static Scope current(Level world, BlockPos pos) {
        Scope scope = CURRENT.get();
        return scope != null && scope.world == world && scope.pos.equals(pos) ? scope : null;
    }

    /** Both anchors follow the native signal check and Forge's successful Pre event. */
    public static boolean prepare(Level world, BlockPos pos, BooleanSupplier powered) {
        Scope scope = current(world, pos);
        return scope == null || scope.prepare(powered);
    }

    public static BlockState planningState(PistonStructureResolver resolver, Level world, BlockPos pos,
            BlockState nativeState) {
        Scope scope = CURRENT.get();
        if (scope == null || !scope.planning || scope.resolver != resolver || scope.world != world) return nativeState;
        scope.observe(pos, nativeState);
        return pos.equals(scope.head) ? scope.plannedHead : nativeState;
    }

    /** Forge's extra emptiness query must see the same narrow head view as getBlockState. */
    public static boolean planningEmpty(PistonStructureResolver resolver, Level world, BlockPos pos,
            Operation<Boolean> original) {
        Scope scope = CURRENT.get();
        if (scope != null && scope.planning && scope.resolver == resolver && scope.world == world
                && !scope.extending && pos.equals(scope.head)
                && scope.plannedHead != scope.cells.get(scope.head).state() && scope.plannedHead.isAir()) return true;
        return original.call(world, pos);
    }

    public static PistonStructureResolver movementResolver(Level world, BlockPos pos, Direction facing,
            boolean extending, Operation<PistonStructureResolver> original) {
        Scope scope = current(world, pos);
        if (scope == null) return original.call(world, pos, facing, extending);
        if (!scope.accepted || scope.facing != facing || scope.extending != extending
                || scope.resolver == null || scope.claimed) {
            throw new IllegalStateException("PISTON_MOVE_WITHOUT_ACCEPTED_PLAN");
        }
        scope.claimed = true;
        return scope.resolver;
    }

    public static boolean readyToMove(Level world, BlockPos pos, Direction facing, boolean extending) {
        Scope scope = current(world, pos);
        return scope == null || scope.accepted && !scope.claimed && scope.resolver != null
                && scope.facing == facing && scope.extending == extending && scope.currentForMovement(false);
    }

    public static boolean resolveMovement(PistonStructureResolver resolver, Operation<Boolean> original) {
        Scope scope = CURRENT.get();
        if (scope == null || !scope.claimed || scope.resolver != resolver) return original.call(resolver);
        if (scope.consumed) throw new IllegalStateException("PISTON_PLAN_ALREADY_CONSUMED");
        scope.consumed = true;
        return scope.resolved && scope.resolver.getToPush().equals(scope.push)
                && scope.resolver.getToDestroy().equals(scope.destroy) && scope.currentForMovement(true);
    }

    /** The native retract eligibility call was already evaluated while planning. */
    public static boolean pullable(BlockState state, Level world, BlockPos target, Direction movement,
            boolean destroy, Direction facing, Operation<Boolean> original) {
        Scope scope = CURRENT.get();
        if (scope != null && scope.world == world && scope.accepted && !scope.extending
                && scope.pullable != null && target.equals(scope.pos.relative(scope.facing, 2))
                && movement == scope.facing.getOpposite() && facing == scope.facing && !destroy) {
            return scope.pullable && state == scope.cells.get(target).state() && scope.cells.get(target).unchanged(scope.world);
        }
        return original.call(state, world, target, movement, destroy, facing);
    }

    public static PushReaction pullReaction(BlockState state, Operation<PushReaction> original) {
        Scope scope = CURRENT.get();
        if (scope != null && scope.accepted && scope.pullReaction != null
                && scope.cells.get(scope.pos.relative(scope.facing, 2)).state() == state) return scope.pullReaction;
        return original.call(state);
    }

    public static final class Scope implements AutoCloseable {
        private final Scope parent;
        private final PistonBaseBlock piston;
        private final ServerLevel world;
        private final BlockPos pos;
        private final BlockPos head;
        private final BlockState initial;
        private final Direction facing;
        private final int type;
        private final boolean extending;
        private final boolean sticky;
        private final Map<BlockPos, NativePistonState.Cell> cells = new LinkedHashMap<>();
        private CraftWorld facade;
        private boolean entered;
        private boolean valid = true;
        private boolean prepared;
        private boolean accepted;
        private boolean planning;
        private boolean resolved;
        private boolean claimed;
        private boolean consumed;
        private Boolean pullable;
        private PushReaction pullReaction;
        private BlockState plannedHead;
        private PistonStructureResolver resolver;
        private List<BlockPos> push = List.of();
        private List<BlockPos> destroy = List.of();

        private Scope(PistonBaseBlock piston, ServerLevel world, BlockPos pos, BlockState state,
                int type, int data, boolean sticky) {
            parent = CURRENT.get();
            this.piston = piston;
            this.world = world;
            this.pos = pos.immutable();
            this.initial = state;
            this.facing = state.getValue(PistonBaseBlock.FACING);
            this.head = pos.relative(facing);
            this.type = type;
            this.extending = type == 0;
            this.sticky = sticky;
            CURRENT.set(this);
            for (Scope other = parent; other != null; other = other.parent) {
                if (other.world == world && other.pos.equals(pos)) return;
            }
            entered = !world.isOutsideBuildHeight(pos) && world.hasChunkAt(pos)
                    && state.getBlock() == piston && (data & 7) == facing.get3DDataValue();
        }

        public boolean entered() {
            if (!entered) return false;
            facade = NativeEntityExtensions.world(world);
            observe(pos, world.getBlockState(pos));
            return live() && cells.get(pos).state() == initial && unchanged(false);
        }

        private void observe(BlockPos target, BlockState state) {
            NativePistonState.Cell previous = cells.get(target);
            if (previous == null) {
                cells.put(target.immutable(), NativePistonState.Cell.capture(world, target, state));
            } else if (previous.state() != state || !previous.unchanged(world)) {
                valid = false;
            }
        }

        private NativePistonState.Cell observe(BlockPos target) {
            observe(target, world.getBlockState(target));
            return cells.get(target);
        }

        private boolean live() {
            NativeEntityExtensions.requireThread(world);
            return valid && NativeEntityExtensions.eventsAvailable() && facade.getHandle() == world
                    && world.getServer().getLevel(world.dimension()) == world
                    && NativeEntityExtensions.world(world) == facade;
        }

        private boolean unchanged(boolean moving) {
            if (!live()) return false;
            for (var cell : cells.values()) {
                if (moving && !extending && (cell.pos().equals(pos) || cell.pos().equals(head))) continue;
                if (!cell.unchanged(world)) return false;
            }
            return true;
        }

        private boolean prepare(BooleanSupplier powered) {
            if (prepared) return accepted;
            prepared = true;
            if (!unchanged(false)) return false;
            var headCell = observe(head);
            plannedHead = headCell.state();
            if (!extending && (plannedHead.is(Blocks.PISTON_HEAD)
                    || plannedHead.is(Blocks.MOVING_PISTON) && headCell.moving() != null
                    && headCell.moving().source() && headCell.moving().previousProgress() < 1.0F)) {
                plannedHead = Blocks.AIR.defaultBlockState();
            }
            if (extending || shouldPull()) {
                resolver = new PistonStructureResolver(world, pos, facing, extending);
                planning = true;
                try {
                    resolved = resolver.resolve();
                } finally {
                    planning = false;
                }
                push = List.copyOf(resolver.getToPush());
                destroy = List.copyOf(resolver.getToDestroy());
                if (extending && !resolved) return false;
            }
            List<Block> affected = new ArrayList<>();
            if (resolved) {
                Direction movement = extending ? facing : facing.getOpposite();
                for (BlockPos moved : push) {
                    observe(moved);
                    observe(moved.relative(movement));
                    affected.add(block(moved));
                }
                for (BlockPos broken : destroy) {
                    observe(broken);
                    affected.add(block(broken));
                }
            }
            if (!unchanged(false)) return false;
            var direction = CraftBlock.notchToBlockFace(extending ? facing : facing.getOpposite());
            BlockPistonEvent event = extending
                    ? new BlockPistonExtendEvent(block(pos), List.copyOf(affected), direction)
                    : new BlockPistonRetractEvent(block(pos), List.copyOf(affected), direction);
            Bukkit.getPluginManager().callEvent(event);
            accepted = !event.isCancelled() && unchanged(false)
                    && powered.getAsBoolean() == extending && unchanged(false);
            return accepted;
        }

        private boolean shouldPull() {
            if (!sticky) return false;
            BlockPos target = pos.relative(facing, 2);
            var cell = observe(target);
            var moving = cell.moving();
            if (cell.state().is(Blocks.MOVING_PISTON) && moving != null
                    && moving.direction() == facing && moving.extending()) return false;
            if (type != 1 || cell.state().isAir()) return false;
            pullable = PistonBaseBlock.isPushable(cell.state(), world, target, facing.getOpposite(), false, facing);
            if (!pullable) return false;
            pullReaction = cell.state().getPistonPushReaction();
            return pullReaction == PushReaction.NORMAL
                    || cell.state().is(Blocks.PISTON) || cell.state().is(Blocks.STICKY_PISTON);
        }

        private Block block(BlockPos target) {
            return facade.getBlockAt(target.getX(), target.getY(), target.getZ());
        }

        private boolean currentForMovement(boolean headCleared) {
            if (!unchanged(true)) return false;
            if (extending) return true;
            if (!NativePistonState.accessible(world, head) || !NativePistonState.accessible(world, pos)) return false;
            BlockState base = world.getBlockState(pos);
            if (!base.is(Blocks.MOVING_PISTON) || base.getValue(MovingPistonBlock.FACING) != facing
                    || base.getValue(MovingPistonBlock.TYPE) != (sticky ? PistonType.STICKY : PistonType.DEFAULT)
                    || !(world.getBlockEntity(pos) instanceof PistonMovingBlockEntity moving)
                    || moving.isRemoved() || moving.getLevel() != world || !moving.getBlockPos().equals(pos)
                    || moving.getBlockState() != base || moving.getDirection() != facing
                    || moving.isExtending() || !moving.isSourcePiston()
                    || moving.getMovedState() != piston.defaultBlockState().setValue(PistonBaseBlock.FACING, facing)) return false;
            var headCell = cells.get(head);
            if (!headCleared && headCell.state().is(Blocks.PISTON_HEAD) && headCell.unchanged(world)) return true;
            if (world.getBlockState(head) != plannedHead) return false;
            if (plannedHead == headCell.state()) return headCell.unchanged(world);
            return world.getBlockEntity(head) == null;
        }

        @Override
        public void close() {
            if (parent == null) CURRENT.remove(); else CURRENT.set(parent);
        }
    }
}
