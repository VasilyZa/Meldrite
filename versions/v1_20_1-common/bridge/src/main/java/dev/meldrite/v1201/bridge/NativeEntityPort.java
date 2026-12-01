package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.EntityPort;
import dev.meldrite.foundation.EntityHandle;
import dev.meldrite.foundation.EntityPosition;
import dev.meldrite.foundation.EntitySpawnReceipt;
import dev.meldrite.foundation.ResourceKey;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import java.util.Objects;
import java.util.Optional;
import java.lang.ref.WeakReference;
import java.lang.ref.ReferenceQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/** Native entity projection used by the event ingress; player identity is UUID based. */
public final class NativeEntityPort implements EntityPort {
    private final MinecraftServer server;
    private final NativeWorldPort worlds;
    private final ConcurrentMap<EntityHandle, Projection> projected = new ConcurrentHashMap<>();
    private final ReferenceQueue<Entity> collected = new ReferenceQueue<>();
    private static final class Projection extends WeakReference<Entity> {
        final EntityHandle handle;
        Projection(EntityHandle handle, Entity entity, ReferenceQueue<Entity> collected) {
            super(entity, collected);
            this.handle = handle;
        }
    }

    public NativeEntityPort(MinecraftServer server, NativeWorldPort worlds) {
        this.server = Objects.requireNonNull(server);
        this.worlds = Objects.requireNonNull(worlds);
    }

    @Override public boolean isValid(EntityHandle handle) {
        return resolve(handle) != null;
    }

    @Override public Optional<EntityInfo> describe(EntityHandle handle) {
        Entity entity = resolve(handle);
        if (entity == null) return Optional.empty();
        EntityPosition position = new EntityPosition(handle.world(), entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        ResourceKey type = new ResourceKey("minecraft", "entity_type", typeId.getNamespace(), typeId.getPath());
        return Optional.of(new EntityInfo(handle, position, type, entity instanceof ServerPlayer, entity.getName().getString()));
    }

    public ServerPlayer player(EntityHandle handle) {
        Entity entity = require(handle);
        if (!(entity instanceof ServerPlayer player)) {
            throw new IllegalStateException("ENTITY_NOT_PRESENT: " + handle.uuid());
        }
        return player;
    }
    public Entity require(EntityHandle handle) {
        Entity entity = resolve(handle);
        if (entity == null) throw new IllegalStateException("ENTITY_NOT_PRESENT: " + handle.uuid());
        return entity;
    }

    /** Retains native identity without inserting a detached entity into its world. */
    public EntityHandle project(Entity entity) {
        requirePrimary();
        if (!(entity.level() instanceof ServerLevel world) || entity.isRemoved()
                || server.getLevel(world.dimension()) != world) {
            throw new IllegalStateException("ENTITY_NOT_IN_LIVE_SERVER_WORLD");
        }
        var handle = new EntityHandle(NativeWorldPort.key(world), entity.getUUID(), (long) entity.getId() + 1);
        Projection previous;
        while ((previous = (Projection) collected.poll()) != null) projected.remove(previous.handle, previous);
        projected.put(handle, new Projection(handle, entity, collected));
        return handle;
    }

    private Entity resolve(EntityHandle handle) {
        var world = worlds.find(handle.world());
        if (world == null) return null;
        WeakReference<Entity> reference = projected.get(handle);
        Entity entity = reference == null ? null : reference.get();
        if (entity != null && !entity.isRemoved() && entity.level() == world && matchesGeneration(handle, entity)) return entity;
        entity = world.getEntity(handle.uuid());
        return entity != null && !entity.isRemoved() && matchesGeneration(handle, entity) ? entity : null;
    }

    @Override public void remove(EntityHandle handle) { requirePrimary(); require(handle).discard(); }

    @Override public EntityPosition position(EntityHandle handle) {
        Entity entity = require(handle);
        return new EntityPosition(handle.world(), entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
    }

    @Override public ResourceKey type(EntityHandle handle) {
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(require(handle).getType());
        return new ResourceKey("minecraft", "entity_type", id.getNamespace(), id.getPath());
    }

    @Override public boolean teleport(EntityHandle handle, EntityPosition position) {
        requirePrimary();
        Entity entity = require(handle);
        if (!position.world().equals(handle.world())) throw new UnsupportedOperationException("CROSS_WORLD_TELEPORT_REQUIRES_REBIND");
        if (entity instanceof ServerPlayer player) {
            player.connection.teleport(position.x(), position.y(), position.z(), position.yaw(), position.pitch());
        } else {
            entity.moveTo(position.x(), position.y(), position.z(), position.yaw(), position.pitch());
        }
        return true;
    }

    @Override public void sendMessage(EntityHandle handle, String message) {
        requirePrimary();
        player(handle).sendSystemMessage(net.minecraft.network.chat.Component.literal(message));
    }

    @Override public EntitySpawnReceipt spawn(ResourceKey type, EntityPosition position) {
        requirePrimary();
        ResourceLocation id = new ResourceLocation(type.entryNamespace(), type.entryPath());
        if (!BuiltInRegistries.ENTITY_TYPE.containsKey(id)) throw new IllegalArgumentException("UNKNOWN_ENTITY_TYPE: " + id);
        var world = worlds.require(position.world());
        Entity entity = BuiltInRegistries.ENTITY_TYPE.get(id).create(world);
        if (entity == null || entity instanceof ServerPlayer) throw new IllegalArgumentException("UNSPAWNABLE_ENTITY_TYPE: " + id);
        entity.moveTo(position.x(), position.y(), position.z(), position.yaw(), position.pitch());
        if (!world.addFreshEntity(entity)) throw new IllegalStateException("NATIVE_ENTITY_SPAWN_REJECTED: " + id);
        return new EntitySpawnReceipt(new EntityHandle(position.world(), entity.getUUID(), (long) entity.getId() + 1), entity.getId(), entity.getName().getString());
    }

    private void requirePrimary() {
        if (!server.isSameThread()) throw new IllegalStateException("ASYNC_ENTITY_WRITE");
    }
    private static boolean matchesGeneration(EntityHandle handle, Entity entity) {
        return handle.generation() == 0 || handle.generation() == (long) entity.getId() + 1;
    }
}
