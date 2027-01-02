package org.bukkit.craftbukkit.v1_20_R1;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeMaterialProjection;
import dev.meldrite.v1201.hook.LightEngineSnapshotAccess;
import dev.meldrite.v1201.hook.LightSectionSnapshotAccess;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.level.lighting.SkyLightEngine;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData;

public final class CraftChunkSnapshot implements org.bukkit.ChunkSnapshot {
    private final int x, z, minY, height;
    private final String worldName;
    private final long captureTime;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Light ZERO = (x, y, z) -> 0;
    private final Section[] sections;
    private final int sectionCount;
    private final int[] highest;
    private final Biome[] biomes;
    private final double[] temperatures;
    private final boolean includeBiome, includeBiomeTemp;
    // Only consumers of BlockData pay for prototypes. Each call still returns an independent clone.
    private final ConcurrentHashMap<BlockState, CraftBlockData> prototypes = new ConcurrentHashMap<>();

    @FunctionalInterface
    private interface Light { int get(int x, int y, int z); }
    private record Section(PalettedContainer<BlockState> blocks, boolean empty, Light sky, Light block) { }

    static CraftChunkSnapshot empty(CraftWorld world, int x, int z, boolean includeBiome, boolean includeBiomeTemp) {
        return new CraftChunkSnapshot(world, x, z, null, true, includeBiome, includeBiomeTemp);
    }

    CraftChunkSnapshot(CraftWorld world, LevelChunk chunk, boolean includeMaxBlockY, boolean includeBiome, boolean includeBiomeTemp) {
        this(world, chunk.getPos().x, chunk.getPos().z, chunk, includeMaxBlockY, includeBiome, includeBiomeTemp);
    }

    private CraftChunkSnapshot(CraftWorld world, int x, int z, LevelChunk chunk,
                               boolean includeMaxBlockY, boolean includeBiome, boolean includeBiomeTemp) {
        ServerLevel nativeWorld = world.getHandle();
        NativeEntityExtensions.requireThread(nativeWorld);
        this.x = x; this.z = z; this.minY = world.getMinHeight(); this.height = world.getMaxHeight() - minY;
        this.worldName = world.getName(); this.captureTime = world.getFullTime();
        this.sectionCount = nativeWorld.getSectionsCount();
        this.includeBiome = includeBiome;
        this.includeBiomeTemp = includeBiomeTemp;
        this.sections = chunk == null ? null : new Section[sectionCount];
        this.highest = chunk != null && includeMaxBlockY ? new int[256] : null;
        this.biomes = chunk != null && includeBiome ? new Biome[biomeCount()] : null;
        this.temperatures = chunk != null && includeBiomeTemp ? new double[biomeCount()] : null;
        if (chunk == null) return;

        var pos = new BlockPos.MutableBlockPos();
        var engine = nativeWorld.getLightEngine();
        var sky = engine.getLayerListener(LightLayer.SKY);
        var block = engine.getLayerListener(LightLayer.BLOCK);
        boolean nativeBlocks = chunk.getClass() == LevelChunk.class && !nativeWorld.isDebug();
        for (int i = 0; i < sections.length; i++) {
            int sectionY = nativeWorld.getSectionYFromSectionIndex(i);
            var source = chunk.getSection(i);
            boolean empty = source.hasOnlyAir();
            PalettedContainer<BlockState> states;
            if (nativeBlocks) {
                var sourceStates = source.getStates();
                // hasOnlyAir describes ticking, not block identity (cave air and void air are distinct).
                boolean defaultAir = empty && sourceStates.data.storage().getBits() == 0 && sourceStates.get(0, 0, 0) == AIR;
                states = defaultAir ? null : sourceStates.copy();
            } else {
                // Debug or custom chunks may override the block state returned by the section.
                states = source.getStates().recreate();
                for (int ly = 0; ly < 16; ly++) for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
                    pos.set((x << 4) + lx, (sectionY << 4) + ly, (z << 4) + lz);
                    if (!nativeWorld.isOutsideBuildHeight(pos)) states.set(lx, ly, lz, chunk.getBlockState(pos));
                }
            }
            var section = SectionPos.of(x, sectionY, z);
            sections[i] = new Section(states, empty, snapshotLight(sky, section, true, pos), snapshotLight(block, section, false, pos));
        }
        if (includeBiome || includeBiomeTemp) {
            int last = (minY + height - 1) >> 2;
            for (int by = minY >> 2; by <= last; by++) for (int bz = 0; bz < 4; bz++) for (int bx = 0; bx < 4; bx++) {
                var entry = chunk.getNoiseBiome((x << 2) + bx, by, (z << 2) + bz);
                int cell = ((by - (minY >> 2)) << 4) | (bz << 2) | bx;
                if (biomes != null) biomes[cell] = dev.meldrite.v1201.compat.NativeRegistryEnumProjection.biome(entry);
                if (temperatures != null) temperatures[cell] = entry.value().getBaseTemperature();
            }
        }
        if (highest != null) {
            for (int bz = 0; bz < 16; bz++) for (int bx = 0; bx < 16; bx++) {
                highest[(bz << 4) | bx] = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, bx, bz);
            }
        }
    }

    private static Light snapshotLight(LayerLightEventListener listener, SectionPos section, boolean sky, BlockPos.MutableBlockPos pos) {
        if (listener == LayerLightEventListener.DummyLightLayerEventListener.INSTANCE) return ZERO;
        if (listener.getClass() == (sky ? SkyLightEngine.class : BlockLightEngine.class)) {
            var storage = ((LightEngineSnapshotAccess) listener).meldrite$lightStorage();
            // The ordinary layer getter can return queued, not yet visible light data.
            DataLayer visible = ((LightSectionSnapshotAccess) storage).meldrite$dataLayer(section.asLong(), false);
            if (visible != null) return visible.copy()::get;
            if (!sky) return ZERO;
            // For an absent vanilla sky section, light is constant over Y at each X/Z.
            byte[] column = new byte[128];
            for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx += 2) {
                pos.set(section.minBlockX() + lx, section.minBlockY(), section.minBlockZ() + lz);
                int first = listener.getLightValue(pos);
                pos.setX(pos.getX() + 1);
                column[(lz << 3) | (lx >> 1)] = (byte) (first | (listener.getLightValue(pos) << 4));
            }
            return (lx, ly, lz) -> (column[(lz << 3) | (lx >> 1)] >>> ((lx & 1) << 2)) & 15;
        }
        // Foreign engines need not have vanilla storage or sky propagation semantics.
        DataLayer values = new DataLayer();
        for (int ly = 0; ly < 16; ly++) for (int lz = 0; lz < 16; lz++) for (int lx = 0; lx < 16; lx++) {
            pos.set(section.minBlockX() + lx, section.minBlockY() + ly, section.minBlockZ() + lz);
            values.set(lx, ly, lz, listener.getLightValue(pos));
        }
        return values::get;
    }

    @Override public int getX() { return x; }
    @Override public int getZ() { return z; }
    @Override public String getWorldName() { return worldName; }
    @Override public Material getBlockType(int x, int y, int z) {
        BlockState state = state(x, y, z);
        Material material = NativeMaterialProjection.material(state.getBlock());
        if (material == null) throw new UnsupportedOperationException("UNREPRESENTABLE_NATIVE_BLOCK_DATA: " + state);
        return material;
    }
    @Override public BlockData getBlockData(int x, int y, int z) {
        return prototype(state(x, y, z)).clone();
    }
    private CraftBlockData prototype(BlockState state) { return prototypes.computeIfAbsent(state, CraftBlockData::fromData); }
    @Override public int getData(int x, int y, int z) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers.toLegacyData(state(x, y, z)) & 0xff; }
    @Override public int getBlockSkyLight(int x, int y, int z) { return light(x, y, z, true); }
    @Override public int getBlockEmittedLight(int x, int y, int z) { return light(x, y, z, false); }
    @Override public int getHighestBlockYAt(int x, int z) {
        requireColumn(x, z);
        if (sections == null) return minY;
        if (highest == null) throw new IllegalStateException("Height data was not captured");
        return highest[(z << 4) | x];
    }
    @Override public Biome getBiome(int x, int z) { return getBiome(x, Math.max(minY, Math.min(minY + height - 1, 63)), z); }
    @Override public Biome getBiome(int x, int y, int z) { requireColumn(x, z); requireY(y); if (!includeBiome) throw new IllegalStateException("Biome data was not captured"); return biomes == null ? Biome.PLAINS : biomes[biomeIndex(x, y, z)]; }
    @Override public double getRawBiomeTemperature(int x, int z) { return getRawBiomeTemperature(x, Math.max(minY, Math.min(minY + height - 1, 63)), z); }
    @Override public double getRawBiomeTemperature(int x, int y, int z) { requireColumn(x, z); requireY(y); if (!includeBiomeTemp) throw new IllegalStateException("Biome temperature data was not captured"); return temperatures == null ? 0.8D : temperatures[biomeIndex(x, y, z)]; }
    @Override public long getCaptureFullTime() { return captureTime; }
    @Override public boolean isSectionEmpty(int section) {
        if (section < 0 || section >= sectionCount) throw new IllegalArgumentException("Invalid chunk section: " + section);
        return sections == null || sections[section].empty;
    }
    @Override public boolean contains(BlockData data) {
        Objects.requireNonNull(data);
        if (!(data instanceof CraftBlockData target)) return false;
        if (sections == null) return prototype(AIR).matches(data);
        var block = target.getState().getBlock();
        var matches = new java.util.IdentityHashMap<BlockState, Boolean>();
        for (Section section : sections) {
            if (section.blocks == null) {
                if (block == AIR.getBlock() && prototype(AIR).matches(data)) return true;
            } else if (section.blocks.maybeHas(state -> state.getBlock() == block)) {
                // A local palette may contain unused entries. Inspect encoded cells, with early exit.
                var encoded = section.blocks.data;
                var storage = encoded.storage();
                if (storage.getBits() == 0) {
                    BlockState state = encoded.palette().valueFor(0);
                    if (matches.computeIfAbsent(state, key -> prototype(key).matches(data))) return true;
                    continue;
                }
                var visited = new it.unimi.dsi.fastutil.ints.IntOpenHashSet();
                for (int i = 0; i < storage.getSize(); i++) {
                    int id = storage.get(i);
                    if (!visited.add(id)) continue;
                    BlockState state = encoded.palette().valueFor(id);
                    if (state.getBlock() == block && matches.computeIfAbsent(state, key -> prototype(key).matches(data))) return true;
                }
            }
        }
        return false;
    }
    @Override public boolean contains(Biome biome) {
        if (!includeBiome) throw new IllegalStateException("Biome data was not captured");
        if (biomes == null) return biome == Biome.PLAINS;
        for (Biome value : biomes) if (value == biome) return true;
        return false;
    }
    private BlockState state(int x, int y, int z) {
        requireColumn(x, z); requireY(y);
        Section section = section(y);
        return section == null || section.blocks == null ? AIR : section.blocks.get(x, y & 15, z);
    }
    private int light(int x, int y, int z, boolean sky) {
        requireColumn(x, z); requireY(y);
        Section section = section(y);
        return section == null ? 0 : (sky ? section.sky : section.block).get(x, y & 15, z);
    }
    private Section section(int y) { return sections == null ? null : sections[(y >> 4) - (minY >> 4)]; }
    private int biomeCount() { return (((minY + height - 1) >> 2) - (minY >> 2) + 1) * 16; }
    private int biomeIndex(int bx, int by, int bz) { return (((by >> 2) - (minY >> 2)) << 4) | ((bz >> 2) << 2) | (bx >> 2); }
    private void requireY(int y) { if (y < minY || y >= minY + height) throw new IllegalArgumentException("Y outside world height: " + y); }
    private static void requireColumn(int x, int z) { if (x < 0 || x > 15 || z < 0 || z > 15) throw new IllegalArgumentException("Chunk-local X/Z must be in [0, 15]"); }
}
