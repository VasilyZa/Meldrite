package org.bukkit.craftbukkit.v1_20_R1;

import dev.meldrite.v1201.compat.NativeChunkTickets;
import dev.meldrite.v1201.compat.NativeChunkPersistentDataAccess;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeEntitySectionAccess;
import dev.meldrite.v1201.compat.WorldBukkitAccess;
import dev.meldrite.v1201.hook.ServerWorldPaperAccessMixin;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import org.bukkit.Chunk;
import org.bukkit.Chunk.LoadLevel;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataContainer;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataTypeRegistry;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

public final class CraftChunk implements Chunk {
    private static final CraftPersistentDataTypeRegistry DATA_TYPES = new CraftPersistentDataTypeRegistry();
    private final CraftWorld world;
    private volatile ServerLevel worldServer;
    private final int x, z;

    public CraftChunk(CraftWorld world, int x, int z) {
        this.world = Objects.requireNonNull(world);
        this.worldServer = world.getHandle();
        this.x = x;
        this.z = z;
    }

    public CraftChunk(LevelChunk chunk) {
        Objects.requireNonNull(chunk, "chunk");
        if (!(chunk.getLevel() instanceof ServerLevel nativeWorld)) {
            throw new IllegalStateException("CRAFT_CHUNK_REQUIRES_SERVER_WORLD");
        }
        if (!(nativeWorld instanceof WorldBukkitAccess worldAccess)) {
            throw new IllegalStateException("WORLD_FACADE_NOT_PRESENT");
        }
        CraftWorld craftWorld = worldAccess.meldrite$getBukkitWorld();
        if (craftWorld == null) throw new IllegalStateException("WORLD_FACADE_NOT_PRESENT");
        if (craftWorld.getHandle() != nativeWorld) throw new IllegalStateException("CRAFT_CHUNK_WORLD_MISMATCH");

        var position = Objects.requireNonNull(chunk.getPos(), "chunk.pos");
        this.world = craftWorld;
        this.worldServer = nativeWorld;
        this.x = position.x;
        this.z = position.z;
    }

    private ServerLevel requireWorldServer() {
        ServerLevel current = worldServer;
        if (current == null) throw new IllegalStateException("STALE_CRAFT_CHUNK");

        ServerLevel canonical;
        try {
            canonical = world.getHandle();
        } catch (IllegalStateException invalidWorld) {
            if ("STALE_CRAFT_WORLD".equals(invalidWorld.getMessage())) {
                throw new IllegalStateException("STALE_CRAFT_CHUNK", invalidWorld);
            }
            if ("UNSUPPORTED_CRAFT_WORLD_REBIND".equals(invalidWorld.getMessage())) {
                throw new IllegalStateException("UNSUPPORTED_CRAFT_CHUNK_REBIND", invalidWorld);
            }
            throw invalidWorld;
        }
        if (canonical != current) throw new IllegalStateException("UNSUPPORTED_CRAFT_CHUNK_REBIND");
        return current;
    }

    public LevelChunk getHandle() {
        var chunk = requireWorldServer().getChunkSource().getChunk(x, z, ChunkStatus.FULL, false);
        if (!(chunk instanceof LevelChunk loaded)) throw new IllegalStateException("CHUNK_NOT_LOADED: " + x + "," + z);
        return loaded;
    }
    /** Returns this chunk at a specific native generation status. */
    public net.minecraft.world.level.chunk.ChunkAccess getHandle(ChunkStatus status) {
        return requireWorldServer().getChunkSource().getChunk(x, z, Objects.requireNonNull(status, "status"), true);
    }
    @Override public int getX() { return x; }
    @Override public int getZ() { return z; }
    @Override public CraftWorld getWorld() { requireWorldServer(); return world; }
    @Override public String toString() { return "CraftChunk{" + x + "," + z + "}"; }
    @Override public Block getBlock(int blockX, int blockY, int blockZ) {
        if (blockX < 0 || blockX > 15 || blockZ < 0 || blockZ > 15) throw new IllegalArgumentException("Chunk-local X/Z must be in [0, 15]");
        ServerLevel current = requireWorldServer();
        if (blockY < current.getMinBuildHeight() || blockY >= current.getMaxBuildHeight()) throw new IllegalArgumentException("Y outside world height: " + blockY);
        return world.getBlockAt((x << 4) + blockX, blockY, (z << 4) + blockZ);
    }
    @Override public org.bukkit.ChunkSnapshot getChunkSnapshot() { return getChunkSnapshot(true, false, false); }
    @Override public org.bukkit.ChunkSnapshot getChunkSnapshot(boolean includeMaxBlockY, boolean includeBiome, boolean includeBiomeTemp) {
        dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(requireWorldServer());
        return new CraftChunkSnapshot(world, getHandle(), includeMaxBlockY, includeBiome, includeBiomeTemp);
    }
    @Override public boolean isEntitiesLoaded() {
        return requireWorldServer().areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(x, z));
    }
    @Override public Entity[] getEntities() {
        ServerLevel current = requireWorldServer();
        if (!current.getServer().isSameThread() || !(current instanceof ServerWorldPaperAccessMixin access)
                || !(access.meldrite$entityManager() instanceof NativeEntitySectionAccess storage)) {
            return scanEntities(current);
        }
        var visible = access.meldrite$entityLookup();
        var candidates = new ArrayList<net.minecraft.world.entity.Entity>();
        long key = net.minecraft.world.level.ChunkPos.asLong(x, z);
        // Storage includes hidden entities. Use the same visible identity as ServerLevel.getAllEntities().
        try (var sections = storage.meldrite$generationEntitySections().getExistingSectionsInChunk(key)) {
            sections.forEach(section -> section.getEntities().forEach(candidate -> {
                if (!(candidate instanceof net.minecraft.world.entity.Entity entity)
                        || entity.isRemoved() || visible.get(entity.getId()) != entity) return;
                var position = entity.chunkPosition();
                if (position.x == x && position.z == z) candidates.add(entity);
            }));
        }
        // Section order changes on vertical movement. Restore the visible map's insertion order.
        if (candidates.size() > 1) {
            for (var entity : candidates) {
                if (NativeEntityExtensions.state(entity).meldrite$trackingOrder() == 0) return scanEntities(current);
            }
            candidates.sort(Comparator.comparingLong(entity -> NativeEntityExtensions.state(entity).meldrite$trackingOrder()));
        }
        Entity[] result = new Entity[candidates.size()];
        for (int i = 0; i < result.length; i++) result[i] = NativeEntityExtensions.bukkit(candidates.get(i));
        return result;
    }
    private Entity[] scanEntities(ServerLevel current) {
        var result = new ArrayList<Entity>();
        for (var nativeEntity : current.getAllEntities()) {
            var position = nativeEntity.chunkPosition();
            if (position.x == x && position.z == z && !nativeEntity.isRemoved()) result.add(NativeEntityExtensions.bukkit(nativeEntity));
        }
        return result.toArray(Entity[]::new);
    }
    @Override public BlockState[] getTileEntities(boolean useSnapshot) {
        return getTileEntities(block -> true, useSnapshot).toArray(BlockState[]::new);
    }
    @Override public Collection<BlockState> getTileEntities(Predicate<Block> predicate, boolean useSnapshot) {
        Objects.requireNonNull(predicate, "predicate");
        var chunk = getHandle();
        List<BlockState> result = new ArrayList<>();
        for (BlockPos position : chunk.getBlockEntities().keySet()) {
            Block block = world.getBlockAt(position.getX(), position.getY(), position.getZ());
            if (predicate.test(block)) result.add(block.getState(useSnapshot));
        }
        return result;
    }
    @Override public boolean isGenerated() { return requireWorldServer().getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) instanceof LevelChunk; }
    @Override public boolean isLoaded() { return requireWorldServer().getChunkSource().hasChunk(x, z); }
    @Override public boolean load(boolean generate) { requireWorldServer(); return world.loadChunk(x, z, generate); }
    @Override public boolean load() { return load(true); }
    @Override public boolean unload(boolean save) { requireWorldServer(); return world.unloadChunk(x, z, save); }
    @Override public boolean unload() { return unload(true); }
    @Override public boolean isSlimeChunk() {
        var random = net.minecraft.world.level.levelgen.WorldgenRandom.seedSlimeChunk(x, z, requireWorldServer().getSeed(), 987234911L);
        return random.nextInt(10) == 0;
    }
    @Override public boolean isForceLoaded() { return requireWorldServer().getForcedChunks().contains(net.minecraft.world.level.ChunkPos.asLong(x, z)); }
    @Override public void setForceLoaded(boolean forced) { requireWorldServer().setChunkForced(x, z, forced); }
    @Override public boolean addPluginChunkTicket(Plugin plugin) { return NativeChunkTickets.addPlugin(requireWorldServer(), x, z, plugin); }
    @Override public boolean removePluginChunkTicket(Plugin plugin) { return NativeChunkTickets.removePlugin(requireWorldServer(), x, z, plugin); }
    @Override public Collection<Plugin> getPluginChunkTickets() { return NativeChunkTickets.plugins(requireWorldServer(), x, z); }
    @Override public long getInhabitedTime() { return getHandle().getInhabitedTime(); }
    @Override public void setInhabitedTime(long time) { dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(requireWorldServer()); getHandle().setInhabitedTime(time); }
    @Override public boolean contains(BlockData data) {
        var nativeData = dev.meldrite.v1201.compat.NativeBlockData.require(Objects.requireNonNull(data));
        for (var section : getHandle().getSections()) if (section.maybeHas(state -> state == nativeData)) return true;
        return false;
    }
    @Override public boolean contains(Biome biome) {
        Objects.requireNonNull(biome);
        var chunk = getHandle();
        for (int section = 0; section < chunk.getSections().length; section++) {
            var values = chunk.getSection(section).getBiomes();
            for (int by = 0; by < 4; by++) for (int bz = 0; bz < 4; bz++) for (int bx = 0; bx < 4; bx++) {
                var projected = dev.meldrite.v1201.compat.NativeRegistryEnumProjection.biome(values.get(bx, by, bz));
                if (biome == projected) return true;
            }
        }
        return false;
    }
    @Override public LoadLevel getLoadLevel() {
        if (!isLoaded()) return LoadLevel.UNLOADED;
        return switch (getHandle().getFullStatus()) {
            case ENTITY_TICKING -> LoadLevel.ENTITY_TICKING;
            case BLOCK_TICKING -> LoadLevel.TICKING;
            case FULL -> LoadLevel.BORDER;
            case INACCESSIBLE -> LoadLevel.INACCESSIBLE;
        };
    }
    @Override public CraftPersistentDataContainer getPersistentDataContainer() {
        return ((NativeChunkPersistentDataAccess) getHandle()).meldrite$getPersistentDataContainer();
    }
}
