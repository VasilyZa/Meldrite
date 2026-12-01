package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.WorldPort;
import dev.meldrite.foundation.BlockPosition;
import dev.meldrite.foundation.ResourceKey;
import dev.meldrite.foundation.WorldKey;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Native 1.20.1 world identity and live block projection. */
public final class NativeWorldPort implements WorldPort {
    private record LookupKey(WorldKey key, net.minecraft.resources.ResourceKey<Level> nativeKey) { }

    private final MinecraftServer server;
    // Bulk queries usually stay in one dimension. Cache its converted key, never the loaded world.
    private volatile LookupKey recentKey;
    private record Identity(UUID uid, String name, String environment) { }
    private final java.util.Map<ServerLevel, Identity> identities = new java.util.concurrent.ConcurrentHashMap<>();

    public NativeWorldPort(MinecraftServer server) { this.server = Objects.requireNonNull(server); }

    @Override public boolean isLoaded(WorldKey key) { return find(key) != null; }
    @Override public int minHeight(WorldKey key) { return require(key).getMinBuildHeight(); }
    @Override public int maxHeight(WorldKey key) { return require(key).getMaxBuildHeight(); }
    @Override public String environment(WorldKey key) {
        ServerLevel world = require(key);
        var identity = identities.get(world);
        if (identity != null) return identity.environment();
        if (world.dimension().equals(net.minecraft.world.level.Level.OVERWORLD)) return "NORMAL";
        if (world.dimension().equals(net.minecraft.world.level.Level.NETHER)) return "NETHER";
        if (world.dimension().equals(net.minecraft.world.level.Level.END)) return "THE_END";
        return "CUSTOM";
    }

    @Override public List<WorldInfo> loadedWorlds() {
        var result = new java.util.ArrayList<WorldInfo>();
        for (ServerLevel world : server.getAllLevels()) result.add(new WorldInfo(key(world), uid(world), name(world)));
        return List.copyOf(result);
    }

    @Override public ResourceKey blockType(BlockPosition position) {
        ServerLevel world = require(position.world());
        Block block = world.getBlockState(new BlockPos(position.x(), position.y(), position.z())).getBlock();
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        if (id == null) throw new IllegalStateException("UNKNOWN_NATIVE_BLOCK");
        return new ResourceKey("minecraft", "block", id.getNamespace(), id.getPath());
    }

    public ServerLevel require(WorldKey key) {
        ServerLevel world = find(key);
        if (world == null) throw new IllegalStateException("WORLD_NOT_LOADED: " + key);
        return world;
    }

    public static WorldKey key(ServerLevel world) {
        ResourceLocation id = world.dimension().location();
        return new WorldKey(new ResourceKey("minecraft", "dimension", id.getNamespace(), id.getPath()));
    }

    ServerLevel find(WorldKey key) {
        var recent = recentKey;
        if (recent != null && recent.key().equals(key)) return server.getLevel(recent.nativeKey());
        var id = key.key();
        if (!id.registryNamespace().equals("minecraft") || !id.registryPath().equals("dimension")) return null;
        var nativeKey = net.minecraft.resources.ResourceKey.create(Registries.DIMENSION, new ResourceLocation(id.entryNamespace(), id.entryPath()));
        var world = server.getLevel(nativeKey);
        if (world != null) recentKey = new LookupKey(key, nativeKey);
        return world;
    }

    public void bindIdentity(ServerLevel world, UUID uid, String name, String environment) {
        if (!server.isSameThread()) throw new IllegalStateException("ASYNC_WORLD_WRITE");
        if (server.getLevel(world.dimension()) != world) throw new IllegalStateException("WORLD_NOT_LOADED");
        var identity = new Identity(Objects.requireNonNull(uid), Objects.requireNonNull(name), Objects.requireNonNull(environment));
        if (identities.putIfAbsent(world, identity) != null) throw new IllegalStateException("WORLD_IDENTITY_ALREADY_BOUND");
    }

    public void unbindIdentity(ServerLevel world) {
        if (!server.isSameThread()) throw new IllegalStateException("ASYNC_WORLD_WRITE");
        identities.remove(world);
    }

    private UUID uid(ServerLevel world) {
        var identity = identities.get(world);
        if (identity != null) return identity.uid();
        return UUID.nameUUIDFromBytes(("meldrite:world:" + key(world).key()).getBytes(StandardCharsets.UTF_8));
    }

    private String name(ServerLevel world) {
        var identity = identities.get(world);
        return identity == null ? world.dimension().location().toString() : identity.name();
    }
}
