package dev.meldrite.v1201.compat;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.IntConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import org.bukkit.Bukkit;
import org.bukkit.event.entity.EntityAirChangeEvent;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;

/** Applies plugin decisions before changing the native air or fire state. */
public final class NativeEntityPhysiologyEvents {
    private static final ThreadLocal<Set<Entity>> AIR = new ThreadLocal<>();
    private static final ThreadLocal<Set<Entity>> FIRE = new ThreadLocal<>();

    private NativeEntityPhysiologyEvents() { }

    private static boolean available(Entity entity) {
        return !entity.level().isClientSide && !entity.isRemoved()
                && NativeEntityExtensions.eventsAvailable()
                && NativeEntityExtensions.state(entity).meldrite$isTracked();
    }

    private static Set<Entity> active(ThreadLocal<Set<Entity>> holder) {
        Set<Entity> active = holder.get();
        if (active == null) {
            active = Collections.newSetFromMap(new IdentityHashMap<>());
            holder.set(active);
        }
        return active;
    }

    private static void release(ThreadLocal<Set<Entity>> holder, Set<Entity> active, Entity entity) {
        active.remove(entity);
        if (active.isEmpty()) holder.remove();
    }

    public static void air(Entity entity, int amount, IntConsumer original, Runnable resync) {
        if (!available(entity) || EntityAirChangeEvent.getHandlerList().getRegisteredListeners().length == 0) {
            original.accept(amount);
            return;
        }
        NativeEntityExtensions.requireThread(entity);
        Set<Entity> active = active(AIR);
        if (!active.add(entity)) {
            original.accept(amount);
            return;
        }
        try {
            var world = entity.level();
            int before = entity.getAirSupply();
            var event = new EntityAirChangeEvent(NativeEntityExtensions.bukkit(entity), amount);
            Bukkit.getPluginManager().callEvent(event);
            if (entity.isRemoved() || entity.level() != world || entity.getAirSupply() != before) return;
            if (event.isCancelled() && before != -1) resync.run();
            else original.accept(event.getAmount());
        } finally {
            release(AIR, active, entity);
        }
    }

    public static void combust(Entity entity, int seconds, IntConsumer original) {
        combust(entity, seconds, null, null, false, true, original);
    }

    public static void combustByEntity(Entity entity, Entity source, int seconds, IntConsumer original) {
        combust(entity, seconds, source, null, false, false, original);
    }

    public static void combustByBlock(Entity entity, BlockPos source, int seconds, IntConsumer original) {
        combust(entity, seconds, null, source, true, true, original);
    }

    private static void combust(Entity entity, int seconds, Entity source, BlockPos position,
                                boolean byBlock, boolean initialOnly, IntConsumer original) {
        if (!available(entity) || initialOnly && entity.getRemainingFireTicks() > 0
                || EntityCombustEvent.getHandlerList().getRegisteredListeners().length == 0) {
            original.accept(seconds);
            return;
        }
        NativeEntityExtensions.requireThread(entity);
        Set<Entity> active = active(FIRE);
        if (!active.add(entity)) {
            original.accept(seconds);
            return;
        }
        try {
            var world = entity.level();
            var location = entity.position();
            int before = entity.getRemainingFireTicks();
            EntityCombustEvent event;
            var victim = NativeEntityExtensions.bukkit(entity);
            if (source != null) {
                event = new EntityCombustByEntityEvent(NativeEntityExtensions.bukkit(source), victim, seconds);
            } else if (byBlock) {
                // Forge fluids can ignite without exposing a unique source block.
                var block = position == null ? null : NativeEntityExtensions.world(
                        (net.minecraft.server.level.ServerLevel) world).getBlockAt(
                        position.getX(), position.getY(), position.getZ());
                event = new EntityCombustByBlockEvent(block, victim, seconds);
            } else {
                event = new EntityCombustEvent(victim, seconds);
            }
            Bukkit.getPluginManager().callEvent(event);
            if (!event.isCancelled() && !entity.isRemoved() && entity.level() == world
                    && entity.position().equals(location) && entity.getRemainingFireTicks() == before
                    && (source == null || !source.isRemoved() && source.level() == world)) {
                original.accept(event.getDuration());
            }
        } finally {
            release(FIRE, active, entity);
        }
    }
}
