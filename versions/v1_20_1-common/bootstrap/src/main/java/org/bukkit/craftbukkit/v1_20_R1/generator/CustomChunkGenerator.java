package org.bukkit.craftbukkit.v1_20_R1.generator;

import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.blending.Blender;
import org.bukkit.World;
import org.bukkit.craftbukkit.v1_20_R1.CraftHeightMap;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.util.RandomSourceWrapper;

/** Delegating native generator with Bukkit's modern generation callbacks. */
public final class CustomChunkGenerator extends InternalChunkGenerator {
    private final ChunkGenerator delegate;
    private final org.bukkit.generator.ChunkGenerator generator;
    private final Supplier<CraftWorld> world;
    private final org.bukkit.generator.WorldInfo worldInfo;

    public CustomChunkGenerator(CraftWorld world, ChunkGenerator delegate, org.bukkit.generator.ChunkGenerator generator) {
        this(() -> Objects.requireNonNull(world, "world"),
                new CraftWorldInfo(world.getHandle(), world.getEnvironment(), delegate), delegate, generator);
    }

    public CustomChunkGenerator(Supplier<CraftWorld> world, org.bukkit.generator.WorldInfo worldInfo,
                                ChunkGenerator delegate, org.bukkit.generator.ChunkGenerator generator) {
        super(Objects.requireNonNull(delegate, "delegate").getBiomeSource(), delegate::getBiomeGenerationSettings);
        this.world = Objects.requireNonNull(world, "world");
        this.delegate = delegate;
        this.generator = Objects.requireNonNull(generator, "generator");
        this.worldInfo = Objects.requireNonNull(worldInfo, "worldInfo");
    }
    public ChunkGenerator getDelegate() { return delegate; }
    @Override public net.minecraft.world.level.biome.BiomeSource getBiomeSource() { return delegate.getBiomeSource(); }
    @Override public int getMinY() { return delegate.getMinY(); }
    @Override public int getGenDepth() { return delegate.getGenDepth(); }
    @Override public int getSeaLevel() { return delegate.getSeaLevel(); }
    @Override public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> structures, RandomState noise, long seed) {
        return delegate.createState(structures, noise, seed);
    }
    @Override public CompletableFuture<ChunkAccess> createBiomes(Executor executor, RandomState noise, Blender blender,
                                                                StructureManager structures, ChunkAccess chunk) {
        return delegate.createBiomes(executor, noise, blender, structures, chunk);
    }
    @Override public int getBaseHeight(int x, int z, net.minecraft.world.level.levelgen.Heightmap.Types type, net.minecraft.world.level.LevelHeightAccessor height, RandomState noise) {
        Random random = seeded(x, z, "base-height");
        try { return generator.getBaseHeight(worldInfo, random, x, z, CraftHeightMap.fromNMS(type)); }
        catch (UnsupportedOperationException ignored) { return delegate.getBaseHeight(x, z, type, height, noise); }
    }
    @Override public NoiseColumn getBaseColumn(int x, int z, net.minecraft.world.level.LevelHeightAccessor height, RandomState noise) { return delegate.getBaseColumn(x, z, height, noise); }
    @Override public void addDebugScreenInfo(List<String> text, RandomState noise, BlockPos pos) { delegate.addDebugScreenInfo(text, noise, pos); }
    @Override protected Codec<? extends ChunkGenerator> codec() { return Codec.unit(this); }

    @Override public void applyCarvers(WorldGenRegion region, long seed, RandomState noise, BiomeManager biomes, StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {
        int x = chunk.getPos().x, z = chunk.getPos().z;
        Random random = seeded(x, z, "caves");
        if (generator.shouldGenerateCaves(worldInfo, random, x, z)) delegate.applyCarvers(region, seed, noise, biomes, structures, chunk, step);
        random.setSeed(seed ^ (((long) x) * 341873128712L) ^ (((long) z) * 132897987541L));
        generator.generateCaves(worldInfo, random, x, z, new CraftChunkData(world.get(), chunk));
    }
    @Override public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState noise, ChunkAccess chunk) {
        int x = chunk.getPos().x, z = chunk.getPos().z;
        Random random = seeded(x, z, "surface");
        if (generator.shouldGenerateSurface(worldInfo, random, x, z)) delegate.buildSurface(region, structures, noise, chunk);
        generator.generateSurface(worldInfo, random, x, z, new CraftChunkData(world.get(), chunk));
        if (generator.shouldGenerateBedrock()) generator.generateBedrock(worldInfo, random, x, z, new CraftChunkData(world.get(), chunk));
    }
    @Override public void spawnOriginalMobs(WorldGenRegion region) {
        if (generator.shouldGenerateMobs(worldInfo, new Random(), region.getCenter().x, region.getCenter().z)) delegate.spawnOriginalMobs(region);
    }
    @Override public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState noise, StructureManager structures, ChunkAccess chunk) {
        int x = chunk.getPos().x, z = chunk.getPos().z;
        CompletableFuture<ChunkAccess> result = generator.shouldGenerateNoise(worldInfo, seeded(x, z, "noise"), x, z)
                ? delegate.fillFromNoise(executor, blender, noise, structures, chunk) : CompletableFuture.completedFuture(chunk);
        return result.thenApplyAsync(value -> {
            generator.generateNoise(worldInfo, seeded(x, z, "noise-callback"), x, z, new CraftChunkData(world.get(), value));
            return value;
        }, executor);
    }
    @Override public void applyBiomeDecoration(WorldGenLevel access, ChunkAccess chunk, StructureManager structures) {
        int x = chunk.getPos().x, z = chunk.getPos().z;
        if (generator.shouldGenerateDecorations(worldInfo, seeded(x, z, "decorations"), x, z)) delegate.applyBiomeDecoration(access, chunk, structures);
    }
    private Random seeded(int x, int z, String stage) {
        return new Random(worldInfo.getSeed() ^ ((long) x * 341873128712L) ^ ((long) z * 132897987541L) ^ stage.hashCode());
    }
    @Deprecated
    private final class CustomBiomeGrid implements org.bukkit.generator.ChunkGenerator.BiomeGrid {
        private final ChunkAccess chunk;
        private CustomBiomeGrid(ChunkAccess chunk) { this.chunk = chunk; }
        @Override public org.bukkit.block.Biome getBiome(int x, int z) { return getBiome(x, 0, z); }
        @Override public org.bukkit.block.Biome getBiome(int x, int y, int z) {
            var entry = chunk.getNoiseBiome(x >> 2, y >> 2, z >> 2);
            return dev.meldrite.v1201.compat.NativeRegistryEnumProjection.biome(entry);
        }
        @Override public void setBiome(int x, int z, org.bukkit.block.Biome biome) {
            for (int y = worldInfo.getMinHeight(); y < worldInfo.getMaxHeight(); y += 4) setBiome(x, y, z, biome);
        }
        @Override public void setBiome(int x, int y, int z, org.bukkit.block.Biome biome) {
            if (biome == org.bukkit.block.Biome.CUSTOM) throw new IllegalArgumentException("CUSTOM biome cannot be generated");
            var id = new net.minecraft.resources.ResourceLocation(biome.getKey().getNamespace(), biome.getKey().getKey());
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id);
            var entry = world.get().getHandle().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getHolder(key).orElseThrow();
            int section = world.get().getHandle().getSectionIndex(y);
            if (section < 0 || section >= chunk.getSections().length) return;
            @SuppressWarnings({"rawtypes", "unchecked"}) var container = (net.minecraft.world.level.chunk.PalettedContainer) chunk.getSection(section).getBiomes();
            container.set((x >> 2) & 3, (y >> 2) & 3, (z >> 2) & 3, entry);
        }
    }
}
