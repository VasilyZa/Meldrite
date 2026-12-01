package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlock;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity;
import org.bukkit.event.block.BellResonateEvent;
import org.bukkit.event.block.BellRingEvent;

/** Bell decisions are applied before ringing effects and before the native resonance consumer. */
public final class NativeBellEvents {
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();

    private NativeBellEvents() { }

    private static boolean enter(Target target) {
        Set<Target> active = ACTIVE.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE.set(active);
        }
        return active.add(target);
    }

    private static void leave(Target target) {
        Set<Target> active = ACTIVE.get();
        active.remove(target);
        if (active.isEmpty()) ACTIVE.remove();
    }

    public static boolean ring(BellBlockEntity bell, Direction direction, Entity actor) {
        Level level = bell.getLevel();
        if (!NativeNaturalBlockEvents.enabled(level)
                || BellRingEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        ServerLevel world = (ServerLevel) level;
        BlockPos pos = bell.getBlockPos();
        var watch = NativeNaturalBlockState.watch(world, pos, null);
        if (watch == null || watch.targetEntity() != bell) return false;
        Target target = new Target(world, pos.immutable());
        if (!enter(target)) return false;
        try {
            Level actorWorld = actor == null ? null : actor.level();
            var actorPosition = actor == null ? null : actor.position();
            var event = new BellRingEvent(watch.facade().getBlockAt(pos.getX(), pos.getY(), pos.getZ()),
                    CraftBlock.notchToBlockFace(direction), actor == null ? null : NativeEntityExtensions.bukkit(actor));
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled() && watch.unchanged() && (actor == null
                    || !actor.isRemoved() && actor.level() == actorWorld && actor.position().equals(actorPosition));
        } finally {
            leave(target);
        }
    }

    public static Stream<LivingEntity> resonate(Level level, BlockPos pos, Stream<LivingEntity> candidates) {
        if (!NativeNaturalBlockEvents.enabled(level)
                || BellResonateEvent.getHandlerList().getRegisteredListeners().length == 0) return candidates;
        ServerLevel world = (ServerLevel) level;
        var watch = NativeNaturalBlockState.watch(world, pos, null);
        List<LivingEntity> originals = candidates.toList();
        if (watch == null || !(watch.targetEntity() instanceof BellBlockEntity)) return Stream.empty();
        Target target = new Target(world, pos.immutable());
        if (!enter(target)) return Stream.empty();
        try {
            var selected = new ArrayList<org.bukkit.entity.LivingEntity>(originals.size());
            for (LivingEntity entity : originals) {
                selected.add((org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(entity));
            }
            var event = new BellResonateEvent(watch.facade().getBlockAt(pos.getX(), pos.getY(), pos.getZ()), selected);
            Bukkit.getPluginManager().callEvent(event);
            if (!watch.unchanged()) return Stream.empty();
            Set<LivingEntity> seen = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
            var accepted = new ArrayList<LivingEntity>();
            for (org.bukkit.entity.LivingEntity facade : event.getResonatedEntities()) {
                if (!(facade instanceof CraftEntity craft) || !(craft.getHandle() instanceof LivingEntity entity)) {
                    throw new IllegalArgumentException("BELL_RESONANCE_ENTITY_HAS_NO_NATIVE_HANDLE");
                }
                if (entity.level() == world && entity.isAlive() && !entity.isRemoved() && seen.add(entity)) {
                    accepted.add(entity);
                }
            }
            return accepted.stream().filter(entity -> watch.unchanged() && entity.level() == world
                    && entity.isAlive() && !entity.isRemoved());
        } finally {
            leave(target);
        }
    }
}
