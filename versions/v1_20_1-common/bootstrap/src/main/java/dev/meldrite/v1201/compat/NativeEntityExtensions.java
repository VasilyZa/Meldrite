package dev.meldrite.v1201.compat;

import dev.meldrite.foundation.EntityHandle;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.paper.facade.IndexedMessenger;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.bridge.NativeWorldPort;
import dev.meldrite.v1201.hook.ServerWorldPaperAccessMixin;
import java.util.Objects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity;
import org.spigotmc.event.entity.EntityDismountEvent;

/** Connects Craft/Paper entity extensions to the live native entity and world. */
public final class NativeEntityExtensions {
    private record Binding(FacadeContext context, NativeEntityPort entities, IndexedMessenger messenger) { }
    private static volatile Binding binding;
    private static final ThreadLocal<Entity> FORCED_DISMOUNT = new ThreadLocal<>();
    private static final ThreadLocal<DimensionBinding> DIMENSION_BINDING = new ThreadLocal<>();

    private NativeEntityExtensions() { }
    public static void bind(FacadeContext context, NativeEntityPort entities) {
        var messenger = Objects.requireNonNull(context).server().getMessenger();
        binding = new Binding(context, Objects.requireNonNull(entities),
                messenger instanceof IndexedMessenger indexed ? indexed : null);
    }

    static IndexedMessenger channelMessenger() {
        var active = binding;
        return active != null && active.context.entitiesReady() ? active.messenger : null;
    }

    public static CraftEntity bukkit(Entity entity) {
        var generation = NativeLimitedRegionEntities.owner(entity);
        if (generation != null) return generation.facade(entity);
        Binding active = requireBinding();
        // The live source can still be queried while its facade is tentatively on a clone.
        for (DimensionBinding scope = DIMENSION_BINDING.get(); scope != null; scope = scope.parent) {
            if (scope.source == entity && scope.facade != null) return scope.facade;
        }
        // Native removal does not end the Bukkit object's lifetime. A dead player
        // remains in the online roster until respawn, which rebinds this facade.
        // Reuse published identity; projecting a new removed entity still rejects below.
        if (entity instanceof PaperEntityAccess access) {
            CraftEntity cached = access.meldrite$getCachedBukkitEntity();
            if (cached != null && cached.meldrite$isCachedFor(active.context, entity)) return cached;
        }
        requireThread(entity);
        if (!(entity.level() instanceof ServerLevel world)) throw new IllegalStateException("ENTITY_NOT_IN_SERVER_WORLD");
        var handle = active.entities.project(entity);
        var facade = (CraftEntity) active.context.projectEntity(handle, entity.getId(), entity instanceof ServerPlayer,
                entity.getName().getString());
        if (entity instanceof PaperEntityAccess access) access.meldrite$setCachedBukkitEntity(facade);
        return facade;
    }

    /** Resolves a facade identity to the live native object for typed API adapters. */
    public static Entity require(EntityHandle handle) {
        return requireBinding().entities.require(handle);
    }
    static boolean isCachedFor(CraftEntity facade, Entity entity) {
        return facade.meldrite$isCachedFor(requireBinding().context, entity);
    }
    public static void rebind(CraftEntity facade, Entity previous, Entity replacement) {
        Binding active = requireBinding();
        requireThread(replacement);
        if (!facade.meldrite$isCachedFor(active.context, previous)) throw new IllegalArgumentException("FOREIGN_ENTITY_FACADE");
        if (!previous.getUUID().equals(replacement.getUUID())) throw new IllegalArgumentException("ENTITY_REBIND_IDENTITY_MISMATCH");
        state(replacement).meldrite$importSessionState(state(previous).meldrite$exportSessionState());
        ((EntitySpawnReasonAccess) replacement).meldrite$importSpawnState(
                ((EntitySpawnReasonAccess) previous).meldrite$exportSpawnState());
        if (previous instanceof PaperLivingPickupAccess source && replacement instanceof PaperLivingPickupAccess target) {
            target.meldrite$setPickupOverride(source.meldrite$getPickupOverride());
        }
        if (previous instanceof PaperItemAccess source && replacement instanceof PaperItemAccess target) {
            target.meldrite$setCanMobPickup(source.meldrite$canMobPickup());
            target.meldrite$setFrictionState(source.meldrite$getFrictionState());
        }
        facade.meldrite$rebindNative(replacement);
        DimensionBinding scope = DIMENSION_BINDING.get();
        while (scope != null && scope.source != previous) scope = scope.parent;
        if (scope == null) state(previous).meldrite$setCachedBukkitEntity(null);
        else scope.facade = facade;
        state(replacement).meldrite$setCachedBukkitEntity(facade);
    }

    /** Keeps queries of a tentative transfer's source on the already published facade. */
    public static DimensionBinding beginDimensionBinding(Entity source) {
        return new DimensionBinding(source);
    }

    public static final class DimensionBinding implements AutoCloseable {
        private final DimensionBinding parent;
        private final Entity source;
        private CraftEntity facade;

        private DimensionBinding(Entity source) {
            this.parent = DIMENSION_BINDING.get();
            this.source = source;
            this.facade = state(source).meldrite$getCachedBukkitEntity();
            if (facade == null && !source.isRemoved() && eventsAvailable()) facade = bukkit(source);
            DIMENSION_BINDING.set(this);
        }

        @Override
        public void close() {
            try {
                CraftEntity cached = state(source).meldrite$getCachedBukkitEntity();
                if (cached != null && !cached.meldrite$isCachedFor(requireBinding().context, source)) {
                    state(source).meldrite$setCachedBukkitEntity(null);
                }
            } finally {
                if (parent == null) DIMENSION_BINDING.remove(); else DIMENSION_BINDING.set(parent);
            }
        }
    }

    public static CraftWorld world(ServerLevel world) {
        requireThread(world);
        var context = requireBinding().context;
        if (world instanceof WorldBukkitAccess access) {
            var cached = access.meldrite$getBukkitWorld();
            if (cached != null && cached.meldrite$isCurrentFor(context, world)) return cached;
        }
        var key = NativeWorldPort.key(world).key();
        var result = context.worldByKey(new org.bukkit.NamespacedKey(key.entryNamespace(), key.entryPath()));
        if (!(result instanceof CraftWorld craft) || craft.getHandle() != world) {
            throw new IllegalStateException("WORLD_FACADE_NOT_PRESENT");
        }
        return craft;
    }

    public static Object lookup(Object value) {
        if (!(value instanceof ServerLevel world)) throw new IllegalArgumentException("NOT_SERVER_WORLD");
        requireThread(world);
        return new io.papermc.paper.chunk.system.entity.EntityLookup(world,
                ((ServerWorldPaperAccessMixin) world).meldrite$entityLookup());
    }

    public static void dismount(Entity entity, boolean suppressCancellation) {
        requireThread(entity);
        if (!entity.isPassenger()) return;
        if (!suppressCancellation) {
            entity.stopRiding();
            return;
        }
        Entity previous = FORCED_DISMOUNT.get();
        FORCED_DISMOUNT.set(entity);
        try { entity.stopRiding(); }
        finally {
            if (previous == null) FORCED_DISMOUNT.remove(); else FORCED_DISMOUNT.set(previous);
        }
    }

    /** Vanilla clears the rider link before removing it from the vehicle's passenger list. */
    public static boolean allowDismount(Entity entity, Entity vehicle) {
        if (!(entity.level() instanceof ServerLevel) || !eventsAvailable()
                || !state(entity).meldrite$isTracked()) return true;
        requireThread(entity);
        boolean cancellable = FORCED_DISMOUNT.get() != entity && !entity.isRemoved() && !vehicle.isRemoved();
        var event = new EntityDismountEvent(bukkit(entity), bukkit(vehicle), cancellable);
        requireBinding().context.server().getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    public static void teleport(ServerGamePacketListenerImpl connection, Location destination) {
        Objects.requireNonNull(destination).checkFinite();
        requireThread(connection.player);
        if (!(destination.getWorld() instanceof CraftWorld world) || world.getHandle() != connection.player.serverLevel()) {
            throw new IllegalArgumentException("CONNECTION_TELEPORT_REQUIRES_SAME_WORLD");
        }
        if (connection.player.isRemoved()) return;
        connection.teleport(destination.getX(), destination.getY(), destination.getZ(),
                destination.getYaw(), destination.getPitch());
    }

    public static PaperEntityAccess state(Entity entity) {
        if (!(entity instanceof PaperEntityAccess access)) throw new IllegalStateException("ENTITY_EXTENSION_MIXIN_MISSING");
        return access;
    }
    public static boolean eventsAvailable() { Binding active = binding; return active != null && active.context.entitiesReady(); }
    public static void tracking(Entity entity, boolean tracked) {
        var access = state(entity);
        if (tracked) {
            ((EntitySpawnReasonAccess) entity).meldrite$recordOrigin();
            var cached = access.meldrite$getCachedBukkitEntity();
            if (cached != null && isCachedFor(cached, entity)) cached.meldrite$restoreIdentity();
        }
        access.meldrite$setTracked(tracked);
    }
    public static void requireThread(Entity entity) {
        var generation = NativeLimitedRegionEntities.owner(entity);
        if (generation != null) {
            generation.requireOpen();
            return;
        }
        if (!(entity.level() instanceof ServerLevel world)) throw new IllegalStateException("ENTITY_NOT_IN_SERVER_WORLD");
        requireThread(world);
    }
    public static void requireThread(ServerLevel world) {
        if (!world.getServer().isSameThread()) throw new IllegalStateException("ASYNC_ENTITY_WRITE");
    }
    static CraftEntity generationFacade(Entity entity, dev.meldrite.craft.EntityDelegate delegate) {
        Binding active = requireBinding();
        return NativeCraftFacades.create(entity, delegate, active.context, active.entities);
    }
    private static Binding requireBinding() {
        Binding active = binding;
        if (active == null) throw new IllegalStateException("ENTITY_FACADES_NOT_BOUND");
        return active;
    }
}
