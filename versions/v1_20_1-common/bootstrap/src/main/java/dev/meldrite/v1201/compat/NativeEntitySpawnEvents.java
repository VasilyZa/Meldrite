package dev.meldrite.v1201.compat;

import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.entity.EntityAccess;
import org.bukkit.Bukkit;
import org.bukkit.event.Cancellable;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.plugin.PluginManager;

/** Coordinates fresh native insertions after the Loader's admission hooks and before UUID registration. */
public final class NativeEntitySpawnEvents {
    private record Scope(Entity entity, boolean loadedFromDisk, Scope parent) {}

    private static final ThreadLocal<Scope> INSERTING = new ThreadLocal<>();
    private static final ThreadLocal<Scope> DISPATCHING = new ThreadLocal<>();
    private static final ThreadLocal<Scope> SUPPRESSED = new ThreadLocal<>();

    private NativeEntitySpawnEvents() {}

    public static void remember(Entity entity, MobSpawnType type) {
        if (entity == null) return;
        SpawnReason reason = switch (type) {
            case NATURAL -> SpawnReason.NATURAL;
            case CHUNK_GENERATION -> SpawnReason.CHUNK_GEN;
            case SPAWNER -> SpawnReason.SPAWNER;
            case BREEDING -> SpawnReason.BREEDING;
            case JOCKEY -> SpawnReason.MOUNT;
            case REINFORCEMENT -> SpawnReason.REINFORCEMENTS;
            // The locked 1.20.1 Bukkit API uses DEFAULT for bucket releases.
            case BUCKET -> SpawnReason.DEFAULT;
            case SPAWN_EGG -> SpawnReason.SPAWNER_EGG;
            case COMMAND -> SpawnReason.COMMAND;
            case DISPENSER -> SpawnReason.DISPENSE_EGG;
            case PATROL -> SpawnReason.PATROL;
            default -> SpawnReason.DEFAULT;
        };
        var state = (EntitySpawnReasonAccess) entity;
        state.meldrite$spawnReason(reason);
        if (type == MobSpawnType.SPAWNER) state.meldrite$markFromMobSpawner();
    }

    public static boolean insert(EntityAccess access, boolean loadedFromDisk, BooleanSupplier operation) {
        if (!(access instanceof Entity entity)) return operation.getAsBoolean();
        if (find(INSERTING.get(), entity) != null || find(DISPATCHING.get(), entity) != null) return false;
        Scope previous = INSERTING.get();
        INSERTING.set(new Scope(entity, loadedFromDisk, previous));
        try {
            return operation.getAsBoolean();
        } finally {
            restore(INSERTING, previous);
        }
    }

    public static boolean register(EntityAccess access, BooleanSupplier operation) {
        if (!(access instanceof Entity entity) || entity instanceof ServerPlayer) return operation.getAsBoolean();
        Scope insertion = find(INSERTING.get(), entity);
        if (insertion == null) return insert(access, false, () -> register(access, operation));
        if (insertion.loadedFromDisk() || find(SUPPRESSED.get(), entity) != null
                || !NativeEntityExtensions.eventsAvailable()) return operation.getAsBoolean();
        NativeEntityExtensions.requireThread(entity);
        SpawnReason reason = ((EntitySpawnReasonAccess) entity).meldrite$spawnReason();
        if (!dispatch(entity, NativeEntityExtensions.bukkit(entity), reason, Bukkit.getPluginManager())) {
            NativeEntitySpawner.discardWithPassengers(entity);
            return false;
        }
        return operation.getAsBoolean();
    }

    public static boolean dispatch(Entity entity, org.bukkit.entity.Entity api, SpawnReason reason, PluginManager events) {
        if (entity.isRemoved() || find(DISPATCHING.get(), entity) != null) return false;
        var state = (EntitySpawnReasonAccess) entity;
        state.meldrite$spawnReason(reason);
        state.meldrite$recordOrigin();
        Scope previous = DISPATCHING.get();
        DISPATCHING.set(new Scope(entity, false, previous));
        try {
            var event = NativeEntitySpawner.spawnEvent(api, reason);
            events.callEvent(event);
            return !((Cancellable) event).isCancelled() && !entity.isRemoved();
        } finally {
            restore(DISPATCHING, previous);
        }
    }

    public static boolean withoutEvent(Entity entity, BooleanSupplier operation) {
        Scope previous = SUPPRESSED.get();
        SUPPRESSED.set(new Scope(entity, false, previous));
        try {
            return operation.getAsBoolean();
        } finally {
            restore(SUPPRESSED, previous);
        }
    }

    private static Scope find(Scope scope, Entity entity) {
        for (Scope current = scope; current != null; current = current.parent()) {
            if (current.entity() == entity) return current;
        }
        return null;
    }

    private static void restore(ThreadLocal<Scope> local, Scope previous) {
        if (previous == null) local.remove();
        else local.set(previous);
    }
}
