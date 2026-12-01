package dev.meldrite.v1201.compat;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.bukkit.event.block.TNTPrimeEvent;

/** Applies a priming decision before the caller removes or consumes the TNT block. */
public final class NativeTntEvents {
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();

    private NativeTntEvents() { }

    public static boolean allow(Level level, BlockPos pos, TNTPrimeEvent.PrimeCause cause,
            Entity source, BlockPos sourceBlock) {
        if (!(level instanceof ServerLevel world) || !NativeEntityExtensions.eventsAvailable()) return true;
        NativeEntityExtensions.requireThread(world);
        Set<Target> active = ACTIVE.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE.set(active);
        }
        Target key = new Target(world, pos.immutable());
        if (!active.add(key)) return false;
        try {
            var before = world.getBlockState(pos);
            var blockEntity = world.getBlockEntity(pos);
            var sourceState = sourceBlock == null ? null : world.getBlockState(sourceBlock);
            boolean sourceRemoved = source != null && source.isRemoved();
            var craftWorld = NativeEntityExtensions.world(world);
            var event = new TNTPrimeEvent(craftWorld.getBlockAt(pos.getX(), pos.getY(), pos.getZ()), cause,
                    source == null ? null : NativeEntityExtensions.bukkit(source),
                    sourceBlock == null ? null
                            : craftWorld.getBlockAt(sourceBlock.getX(), sourceBlock.getY(), sourceBlock.getZ()));
            org.bukkit.Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled() && world.getBlockState(pos) == before
                    && world.getBlockEntity(pos) == blockEntity
                    && (sourceBlock == null || world.getBlockState(sourceBlock) == sourceState)
                    && (source == null || source.level() == world && source.isRemoved() == sourceRemoved);
        } finally {
            active.remove(key);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }
}
