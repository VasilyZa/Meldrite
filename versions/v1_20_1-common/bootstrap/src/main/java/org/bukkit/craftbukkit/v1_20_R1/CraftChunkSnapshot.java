package org.bukkit.craftbukkit.v1_20_R1;

import java.util.Arrays;
import java.util.IdentityHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData;

public final class CraftChunkSnapshot implements org.bukkit.ChunkSnapshot {
    private final int x, z, minY, height;
    private final String worldName;
    private final long captureTime;
    private final BlockData[] blocks;
    private final byte[] light;
    private final int[] highest;
    private final Biome[] biomes;
    private final double[] temperatures;
    private final boolean[] emptySections;

    static CraftChunkSnapshot empty(CraftWorld world, int x, int z, boolean includeBiome, boolean includeBiomeTemp) {
        return new CraftChunkSnapshot(world, x, z, null, includeBiome, includeBiomeTemp);
    }

    CraftChunkSnapshot(CraftWorld world, LevelChunk chunk, boolean includeBiome, boolean includeBiomeTemp) {
        this(world, chunk.getPos().x, chunk.getPos().z, chunk, includeBiome, includeBiomeTemp);
    }

    private CraftChunkSnapshot(CraftWorld world, int x, int z, LevelChunk chunk, boolean includeBiome, boolean includeBiomeTemp) {
        this.x = x; this.z = z; this.minY = world.getMinHeight(); this.height = world.getMaxHeight() - minY;
        this.worldName = world.getName(); this.captureTime = world.getFullTime();
        int size = 16 * 16 * height;
        this.blocks = new BlockData[size]; this.light = new byte[size];
        this.highest = new int[256]; this.biomes = includeBiome ? new Biome[biomeCount()] : null;
        this.temperatures = includeBiomeTemp ? new double[biomeCount()] : null;
        this.emptySections = new boolean[(height + 15) >> 4];
        if (chunk == null) {
            Arrays.fill(emptySections, true);
            Arrays.fill(blocks, CraftBlockData.fromData(Blocks.AIR.defaultBlockState()));
            Arrays.fill(highest, minY);
            if (biomes != null) Arrays.fill(biomes, Biome.PLAINS);
            if (temperatures != null) Arrays.fill(temperatures, 0.8D);
            return;
        }
        var nativeWorld = world.getHandle();
        for (int section = 0; section < emptySections.length; section++) {
            emptySections[section] = (section + 1) * 16 <= height && chunk.getSection(section).hasOnlyAir();
        }
        // Native states are immutable. The shared prototypes never escape getBlockData without a clone.
        var palette = new IdentityHashMap<BlockState, BlockData>();
        var pos = new BlockPos.MutableBlockPos();
        int index = 0;
        for (int iy = 0; iy < height; iy++) {
            int by = minY + iy;
            // The original height scan only required representable materials above the bottom layer.
            if (iy == 1) palette.clear();
            boolean sampleBiomes = (includeBiome || includeBiomeTemp) && (iy == 0 || (by & 3) == 0);
            for (int bz = 0; bz < 16; bz++) for (int bx = 0; bx < 16; bx++, index++) {
                pos.set((x << 4) + bx, by, (z << 4) + bz);
                BlockState state = chunk.getBlockState(pos);
                BlockData data = palette.get(state);
                if (data == null) {
                    data = CraftBlockData.fromData(state);
                    if (iy != 0) data.getMaterial();
                    palette.put(state, data);
                }
                blocks[index] = data;
                int sky = nativeWorld.getBrightness(LightLayer.SKY, pos);
                int emitted = nativeWorld.getBrightness(LightLayer.BLOCK, pos);
                light[index] = (byte) ((sky << 4) | emitted);
                if (sampleBiomes && ((bx | bz) & 3) == 0) {
                    var entry = chunk.getNoiseBiome((x << 2) + (bx >> 2), by >> 2, (z << 2) + (bz >> 2));
                    int cell = biomeIndex(bx, by, bz);
                    if (biomes != null) biomes[cell] = dev.meldrite.v1201.compat.NativeRegistryEnumProjection.biome(entry);
                    if (temperatures != null) temperatures[cell] = entry.value().getBaseTemperature();
                }
            }
        }
        for (int bz = 0; bz < 16; bz++) for (int bx = 0; bx < 16; bx++) {
            highest[(bz << 4) | bx] = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, bx, bz);
        }
    }

    @Override public int getX() { return x; }
    @Override public int getZ() { return z; }
    @Override public String getWorldName() { return worldName; }
    @Override public Material getBlockType(int x, int y, int z) { return blocks[index(x, y, z)].getMaterial(); }
    @Override public BlockData getBlockData(int x, int y, int z) { return blocks[index(x, y, z)].clone(); }
    @Override public int getData(int x, int y, int z) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers.toLegacyData(dev.meldrite.v1201.compat.NativeBlockData.require(getBlockData(x, y, z))) & 0xff; }
    @Override public int getBlockSkyLight(int x, int y, int z) { return (light[index(x, y, z)] & 0xff) >>> 4; }
    @Override public int getBlockEmittedLight(int x, int y, int z) { return light[index(x, y, z)] & 15; }
    @Override public int getHighestBlockYAt(int x, int z) { requireColumn(x, z); return highest[(z << 4) | x]; }
    @Override public Biome getBiome(int x, int z) { return getBiome(x, Math.max(minY, Math.min(minY + height - 1, 63)), z); }
    @Override public Biome getBiome(int x, int y, int z) { requireColumn(x, z); requireY(y); if (biomes == null) throw new IllegalStateException("Biome data was not captured"); return biomes[biomeIndex(x, y, z)]; }
    @Override public double getRawBiomeTemperature(int x, int z) { return getRawBiomeTemperature(x, Math.max(minY, Math.min(minY + height - 1, 63)), z); }
    @Override public double getRawBiomeTemperature(int x, int y, int z) { requireColumn(x, z); requireY(y); if (temperatures == null) throw new IllegalStateException("Biome temperature data was not captured"); return temperatures[biomeIndex(x, y, z)]; }
    @Override public long getCaptureFullTime() { return captureTime; }
    @Override public boolean isSectionEmpty(int section) { if (section < 0 || section >= emptySections.length) throw new IllegalArgumentException("Invalid chunk section: " + section); return emptySections[section]; }
    @Override public boolean contains(BlockData data) { java.util.Objects.requireNonNull(data); for (BlockData block : blocks) if (block.matches(data)) return true; return false; }
    @Override public boolean contains(Biome biome) { if (biomes == null) throw new IllegalStateException("Biome data was not captured"); for (Biome value : biomes) if (value == biome) return true; return false; }
    private int biomeCount() { return (((minY + height - 1) >> 2) - (minY >> 2) + 1) * 16; }
    private int biomeIndex(int bx, int by, int bz) { return (((by >> 2) - (minY >> 2)) << 4) | ((bz >> 2) << 2) | (bx >> 2); }
    private int index(int bx, int by, int bz) { requireColumn(bx, bz); requireY(by); return (((by - minY) * 16 + bz) << 4) | bx; }
    private void requireY(int y) { if (y < minY || y >= minY + height) throw new IllegalArgumentException("Y outside world height: " + y); }
    private static void requireColumn(int x, int z) { if (x < 0 || x > 15 || z < 0 || z > 15) throw new IllegalArgumentException("Chunk-local X/Z must be in [0, 15]"); }
}
