package dev.meldrite.v1201.compat;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.FluidLevelChangeEvent;

/** Decisions immediately before the native fluid algorithm commits a change. */
public final class NativeFluidEvents {
    private record Target(ServerLevel world, BlockPos pos) { }
    public record Flow(boolean allowed, boolean sourceUnchanged) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();

    private NativeFluidEvents() { }

    public static Flow flow(Level level, BlockPos source, BlockState sourceState, Direction direction,
            BlockPos target, BlockState targetState) {
        if (!NativeNaturalBlockEvents.enabled(level)) return new Flow(true, true);
        ServerLevel world = (ServerLevel) level;
        var watch = NativeNaturalBlockState.watch(world, target, source);
        if (watch == null || watch.before() != targetState || watch.sourceState() != sourceState) {
            return new Flow(false, false);
        }
        Target key = new Target(world, target.immutable());
        if (!enter(key)) return new Flow(false, watch.sourceUnchanged());
        try {
            if (BlockFromToEvent.getHandlerList().getRegisteredListeners().length == 0) {
                return new Flow(watch.unchanged(), watch.sourceUnchanged());
            }
            var event = new BlockFromToEvent(watch.facade().getBlockAt(source.getX(), source.getY(), source.getZ()),
                    CraftBlock.notchToBlockFace(direction));
            Bukkit.getPluginManager().callEvent(event);
            return new Flow(!event.isCancelled() && watch.unchanged(), watch.sourceUnchanged());
        } finally {
            leave(key);
        }
    }

    public static NativeNaturalBlockEvents.Change level(Level level, BlockPos pos, BlockState proposed,
            NativeNaturalBlockState.Watch watch) {
        if (!NativeNaturalBlockEvents.enabled(level)) {
            return new NativeNaturalBlockEvents.Change(true, proposed, null);
        }
        NativeEntityExtensions.requireThread((ServerLevel) level);
        if (watch == null || !watch.unchanged()) return new NativeNaturalBlockEvents.Change(false, proposed, watch);
        Target key = new Target((ServerLevel) level, pos.immutable());
        if (!enter(key)) return new NativeNaturalBlockEvents.Change(false, proposed, watch);
        try {
            if (FluidLevelChangeEvent.getHandlerList().getRegisteredListeners().length == 0) {
                return new NativeNaturalBlockEvents.Change(watch.unchanged(), proposed, watch);
            }
            var event = new FluidLevelChangeEvent(watch.facade().getBlockAt(pos.getX(), pos.getY(), pos.getZ()),
                    CraftBlockData.fromData(proposed));
            Bukkit.getPluginManager().callEvent(event);
            return new NativeNaturalBlockEvents.Change(!event.isCancelled() && watch.unchanged(),
                    ((CraftBlockData) event.getNewData()).getState(), watch);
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
