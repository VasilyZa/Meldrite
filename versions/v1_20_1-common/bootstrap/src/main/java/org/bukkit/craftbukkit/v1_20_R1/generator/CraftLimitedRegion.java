package org.bukkit.craftbukkit.v1_20_R1.generator;

import dev.meldrite.v1201.compat.NativeBlockData;
import dev.meldrite.v1201.compat.NativeEntitySpawner;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import dev.meldrite.v1201.compat.NativeRegionQueries;
import dev.meldrite.v1201.compat.WorldBukkitAccess;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.bukkit.HeightMap;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.v1_20_R1.CraftHeightMap;
import org.bukkit.craftbukkit.v1_20_R1.CraftRegionAccessor;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockEntityState;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData;
import org.bukkit.craftbukkit.v1_20_R1.util.BlockStateListPopulator;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Consumer;

/** Bounded, callback-owned access to the chunks participating in generation. */
public final class CraftLimitedRegion extends CraftRegionAccessor implements LimitedRegion, AutoCloseable {
    private final WorldGenLevel access;
    private final CraftWorld world;
    private final int centerChunkX;
    private final int centerChunkZ;
    private final int buffer;
    private final BoundingBox region;
    private final NativeLimitedRegionEntities entities;
    private final Thread owner = Thread.currentThread();
    private boolean active = true;

    public CraftLimitedRegion(WorldGenLevel access, ChunkPos center) {
        this(access, center, 16);
    }

    public CraftLimitedRegion(WorldGenLevel access, ChunkPos center, int buffer) {
        this.access = Objects.requireNonNull(access, "access");
        this.world = Objects.requireNonNull(((WorldBukkitAccess) access.getLevel()).meldrite$getBukkitWorld(),
                "Generation world has no canonical Bukkit facade");
        this.centerChunkX = center.x;
        this.centerChunkZ = center.z;
        if (buffer < 0 || buffer > 16) throw new IllegalArgumentException("Invalid generation region buffer");
        this.buffer = buffer;
        this.region = new BoundingBox(center.getMinBlockX() - buffer, access.getMinBuildHeight(),
                center.getMinBlockZ() - buffer, center.getMinBlockX() + 16 + buffer,
                access.getMaxBuildHeight(), center.getMinBlockZ() + 16 + buffer);
        this.entities = new NativeLimitedRegionEntities(access, world, region);
    }

    public WorldGenLevel getHandle() { requireActive(); return access; }
    @Override public World getWorld() { requireActive(); return world; }
    @Override public int getBuffer() { requireActive(); return buffer; }
    @Override public int getCenterChunkX() { requireActive(); return centerChunkX; }
    @Override public int getCenterChunkZ() { requireActive(); return centerChunkZ; }

    @Override public NamespacedKey getKey() { requireActive(); return world.getKey(); }
    @Override public io.papermc.paper.world.MoonPhase getMoonPhase() {
        requireActive();
        return io.papermc.paper.world.MoonPhase.getPhase(access.getMoonPhase());
    }

    @Override public boolean lineOfSightExists(Location from, Location to) {
        requireActive();
        checkLocation(from);
        checkLocation(to);
        position(from.getBlockX(), from.getBlockY(), from.getBlockZ());
        position(to.getBlockX(), to.getBlockY(), to.getBlockZ());
        return NativeRegionQueries.lineOfSightExists(access, world, from, to);
    }

    @Override public boolean hasCollisionsIn(BoundingBox box) {
        requireActive();
        if (!region.contains(Objects.requireNonNull(box, "box"))) {
            throw new IllegalArgumentException("Collision bounds are outside the generation region");
        }
        return NativeRegionQueries.hasCollisionsIn(access, box);
    }

    @Override protected World world() {
        requireActive();
        throw new UnsupportedOperationException("GENERATION_REGION_LIVE_WORLD_ACCESS");
    }

    @Override public boolean isInRegion(Location location) {
        checkLocation(location);
        return isInRegion(location.getBlockX(), location.getBlockY(), location.getBlockZ());
    }

    @Override public boolean isInRegion(int x, int y, int z) {
        requireActive();
        return region.contains(x, y, z);
    }

    private void requireActive() {
        if (Thread.currentThread() != owner) throw new IllegalStateException("GENERATION_REGION_WRONG_THREAD");
        if (!active) throw new IllegalStateException("GENERATION_REGION_CLOSED");
    }

    private BlockPos position(int x, int y, int z) {
        if (!isInRegion(x, y, z)) throw new IllegalArgumentException("Location is outside the generation region");
        return new BlockPos(x, y, z);
    }

    private ChunkAccess chunk(BlockPos position) {
        return Objects.requireNonNull(access.getChunk(position.getX() >> 4, position.getZ() >> 4,
                ChunkStatus.EMPTY, true), "Generation chunk is missing");
    }

    @Override public List<Entity> getEntities() {
        requireActive();
        return entities.entities();
    }

    @Override public List<LivingEntity> getLivingEntities() {
        return getEntities().stream().filter(LivingEntity.class::isInstance).map(LivingEntity.class::cast).toList();
    }

    @Override public <T extends Entity> Collection<T> getEntitiesByClass(Class<T> type) {
        requireActive();
        Objects.requireNonNull(type, "type");
        return getEntities().stream().filter(type::isInstance).map(type::cast).toList();
    }

    @Override public Collection<Entity> getEntitiesByClasses(Class<?>... types) {
        requireActive();
        Objects.requireNonNull(types, "types");
        for (Class<?> type : types) Objects.requireNonNull(type, "type");
        return getEntities().stream().filter(entity -> Arrays.stream(types).anyMatch(type -> type.isInstance(entity))).toList();
    }

    @Override public Entity spawnEntity(Location location, EntityType type) {
        return spawnEntity(location, type, true);
    }

    @Override public Entity spawnEntity(Location location, EntityType type, boolean randomizeData) {
        requireActive();
        return entities.spawn(location, type, Entity.class, randomizeData, null, SpawnReason.CUSTOM);
    }

    @Override public <T extends Entity> T spawn(Location location, Class<T> type) {
        return spawn(location, type, true, null);
    }

    @Override public <T extends Entity> T spawn(Location location, Class<T> type, boolean randomizeData, Consumer<T> consumer) {
        requireActive();
        return entities.spawn(location, NativeEntitySpawner.type(type), type, randomizeData, consumer, SpawnReason.CUSTOM);
    }

    @Override public <T extends Entity> T spawn(Location location, Class<T> type, Consumer<T> consumer, SpawnReason reason) {
        requireActive();
        return entities.spawn(location, NativeEntitySpawner.type(type), type, true, consumer, reason);
    }

    public void commitEntities() {
        requireActive();
        entities.commit();
    }

    @Override public Biome getBiome(int x, int y, int z) {
        return dev.meldrite.v1201.compat.NativeRegistryEnumProjection.biome(access.getBiome(position(x, y, z)));
    }

    @Override public Biome getComputedBiome(int x, int y, int z) { return getBiome(x, y, z); }

    @Override public void setBiome(int x, int y, int z, Biome biome) {
        BlockPos position = position(x, y, z);
        Objects.requireNonNull(biome, "biome");
        ResourceKey<net.minecraft.world.level.biome.Biome> key = ResourceKey.create(Registries.BIOME,
                new ResourceLocation(biome.getKey().getNamespace(), biome.getKey().getKey()));
        var entry = access.registryAccess().registryOrThrow(Registries.BIOME).getHolder(key)
                .orElseThrow(() -> new IllegalArgumentException("Unknown native biome " + biome.getKey()));
        ChunkAccess chunk = chunk(position);
        var container = chunk.getSection(chunk.getSectionIndex(y)).getBiomes();
        if (!(container instanceof PalettedContainer<?> palette)) {
            throw new IllegalStateException("Generation biome container is immutable");
        }
        @SuppressWarnings("unchecked")
        var writable = (PalettedContainer<Holder<net.minecraft.world.level.biome.Biome>>) palette;
        writable.set((x >> 2) & 3, (y >> 2) & 3, (z >> 2) & 3, entry);
        chunk.setUnsaved(true);
    }

    @Override public CraftBlockState getBlockState(int x, int y, int z) {
        BlockPos position = position(x, y, z);
        return CraftBlockState.createCaptured(this, position, access.getBlockState(position), access.getBlockEntity(position));
    }

    @Override public BlockData getBlockData(int x, int y, int z) {
        return CraftBlockData.fromData(access.getBlockState(position(x, y, z)));
    }

    @Override public Material getType(int x, int y, int z) { return getBlockData(x, y, z).getMaterial(); }

    @Override public void setBlockData(int x, int y, int z, BlockData data) {
        write(position(x, y, z), NativeBlockData.require(data), null);
    }

    @Override public void setType(int x, int y, int z, Material material) {
        setBlockData(x, y, z, Objects.requireNonNull(material, "material").createBlockData());
    }

    @Override public void setBlockState(int x, int y, int z, BlockState state) {
        BlockPos position = position(x, y, z);
        if (!(state instanceof CraftBlockState craft)) {
            throw new IllegalArgumentException("BlockState is not backed by the active CraftBukkit implementation");
        }
        write(position, craft.getHandle(), craft);
    }

    public boolean update(CraftBlockState state, boolean force) {
        BlockPos position = position(state.getX(), state.getY(), state.getZ());
        if (!state.isPlaced() || state.getWorld() != world) throw new IllegalArgumentException("BlockState belongs to a different world");
        if (!force && access.getBlockState(position).getBlock() != state.getHandle().getBlock()) return false;
        write(position, state.getHandle(), state);
        return true;
    }

    private void write(BlockPos position, net.minecraft.world.level.block.state.BlockState state, CraftBlockState snapshot) {
        BlockEntity restored = null;
        if (snapshot instanceof CraftBlockEntityState<?> tile) {
            if (!tile.getSnapshot().getType().isValid(state)) {
                throw new IllegalArgumentException("Block entity snapshot does not match the requested block type");
            }
            CompoundTag tag = tile.getSnapshot().saveWithFullMetadata().copy();
            tag.merge(tile.getSnapshotNBT());
            tag.putInt("x", position.getX());
            tag.putInt("y", position.getY());
            tag.putInt("z", position.getZ());
            restored = BlockEntity.loadStatic(position, state, tag);
            if (restored == null || restored.getType() != tile.getSnapshot().getType()) {
                throw new IllegalStateException("GENERATION_BLOCK_ENTITY_RESTORE_FAILED " + position);
            }
        }
        if (!access.setBlock(position, state, 18, 512) && !access.getBlockState(position).equals(state)) {
            throw new IllegalStateException("GENERATION_BLOCK_WRITE_REJECTED " + position);
        }
        ChunkAccess chunk = chunk(position);
        if (restored != null) {
            chunk.removeBlockEntity(position);
            chunk.setBlockEntity(restored);
            chunk.setUnsaved(true);
        } else {
            BlockEntity cached = chunk.getBlockEntity(position);
            if (cached != null && !cached.getType().isValid(state)) {
                // ProtoChunk can retain the previous instance alongside the new DUMMY tag.
                CompoundTag pending = chunk.getBlockEntityNbt(position);
                chunk.removeBlockEntity(position);
                if (pending != null) chunk.setBlockEntityNbt(pending);
                chunk.setUnsaved(true);
            }
        }
    }

    @Override public List<BlockState> getTileEntities() {
        requireActive();
        List<BlockState> result = new ArrayList<>();
        for (int x = ((int) region.getMinX()) >> 4; x <= (((int) region.getMaxX()) - 1) >> 4; x++) {
            for (int z = ((int) region.getMinZ()) >> 4; z <= (((int) region.getMaxZ()) - 1) >> 4; z++) {
                ChunkAccess chunk = chunk(new BlockPos(x << 4, access.getMinBuildHeight(), z << 4));
                for (BlockPos position : List.copyOf(chunk.getBlockEntitiesPos())) {
                    if (isInRegion(position.getX(), position.getY(), position.getZ())) {
                        result.add(getBlockState(position.getX(), position.getY(), position.getZ()));
                    }
                }
            }
        }
        return result;
    }

    @Override public int getHighestBlockYAt(int x, int z) { return getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING); }
    @Override public int getHighestBlockYAt(Location location) { return getHighestBlockYAt(location, HeightMap.MOTION_BLOCKING); }
    @Override public int getHighestBlockYAt(Location location, HeightMap heightMap) {
        checkLocation(location);
        return getHighestBlockYAt(location.getBlockX(), location.getBlockZ(), heightMap);
    }
    @Override public int getHighestBlockYAt(int x, int z, HeightMap heightMap) {
        position(x, access.getMinBuildHeight(), z);
        return access.getHeight(CraftHeightMap.toNMS(Objects.requireNonNull(heightMap, "heightMap")), x, z) - 1;
    }

    @Override public boolean generateTree(Location location, Random random, TreeType type) {
        return generateTree(location, random, type, (Predicate<BlockState>) null);
    }
    @Override public boolean generateTree(Location location, Random random, TreeType type, Consumer<BlockState> consumer) {
        return generateTree(location, random, type, (Predicate<BlockState>) state -> {
            if (consumer != null) consumer.accept(state);
            return true;
        });
    }
    @Override public boolean generateTree(Location location, Random random, TreeType type, Predicate<BlockState> predicate) {
        checkLocation(location);
        position(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        Objects.requireNonNull(random, "random");
        Objects.requireNonNull(type, "type");
        BlockStateListPopulator captured = new BlockStateListPopulator(access);
        boolean generated = world.generateTree(captured, location, random, type);
        for (BlockPos position : captured.getBlocks().keySet()) position(position.getX(), position.getY(), position.getZ());
        for (var entry : captured.getBlocks().entrySet()) {
            CraftBlockState state = CraftBlockState.createCaptured(this, entry.getKey(), entry.getValue(), captured.getBlockEntity(entry.getKey()));
            if (predicate == null || predicate.test(state)) state.update(true, false);
        }
        return generated;
    }

    @Override public void scheduleBlockUpdate(int x, int y, int z) {
        BlockPos position = position(x, y, z);
        access.scheduleTick(position, access.getBlockState(position).getBlock(), 0);
    }
    @Override public void scheduleFluidUpdate(int x, int y, int z) {
        BlockPos position = position(x, y, z);
        access.scheduleTick(position, access.getFluidState(position).getType(), 0);
    }
    @Override public void close() {
        requireActive();
        entities.close();
        active = false;
    }
}
