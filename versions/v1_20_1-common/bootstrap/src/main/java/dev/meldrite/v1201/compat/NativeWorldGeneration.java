package dev.meldrite.v1201.compat;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.generator.CustomChunkGenerator;
import org.bukkit.craftbukkit.v1_20_R1.generator.CustomWorldChunkManager;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;

/** Prepares generation before ServerLevel construction and binds its canonical Bukkit world afterwards. */
public final class NativeWorldGeneration {
    private NativeWorldGeneration() { }

    public static Prepared prepare(MinecraftServer server, WorldCreator creator, World.Environment environment,
                                   UUID uid, long seed, LevelStem original) {
        ChunkGenerator nativeGenerator = original.generator();
        var noiseSettings = nativeGenerator instanceof NoiseBasedChunkGenerator noise
                ? noise.generatorSettings().value() : NoiseGeneratorSettings.dummy();
        Climate.Sampler sampler = RandomState.create(noiseSettings,
                server.registryAccess().lookupOrThrow(Registries.NOISE), seed).sampler();
        BiomeProvider vanilla = vanilla(nativeGenerator.getBiomeSource(), sampler);
        WorldInfo info = new Snapshot(creator.name(), uid, environment, seed, original.type().value().minY(),
                original.type().value().minY() + original.type().value().height(), vanilla);
        var generator = creator.generator();
        var provider = creator.biomeProvider();
        if (provider == null && generator != null) provider = generator.getDefaultBiomeProvider(info);
        if (provider != null) {
            // Keep the persisted native stem free of runtime-only Bukkit biome sources.
            var ops = RegistryOps.create(NbtOps.INSTANCE, server.registryAccess());
            var encoded = ChunkGenerator.CODEC.encodeStart(ops, nativeGenerator).getOrThrow(false,
                    message -> { throw new IllegalArgumentException("WORLD_GENERATOR_CLONE_FAILED: " + message); });
            nativeGenerator = ChunkGenerator.CODEC.parse(ops, encoded).getOrThrow(false,
                    message -> { throw new IllegalArgumentException("WORLD_GENERATOR_CLONE_FAILED: " + message); });
            ((ChunkGeneratorBiomeAccess) nativeGenerator).meldrite$biomeSource(new CustomWorldChunkManager(
                    info, provider, server.registryAccess().registryOrThrow(Registries.BIOME)));
        }
        return new Prepared(original.type(), nativeGenerator, generator, provider, info);
    }

    public static BiomeProvider vanilla(BiomeSource source, Climate.Sampler sampler) {
        List<org.bukkit.block.Biome> biomes = source.possibleBiomes().stream().map(NativeWorldGeneration::biome).distinct().toList();
        return new BiomeProvider() {
            @Override public org.bukkit.block.Biome getBiome(WorldInfo info, int x, int y, int z) {
                return biome(source.getNoiseBiome(x >> 2, y >> 2, z >> 2, sampler));
            }
            @Override public List<org.bukkit.block.Biome> getBiomes(WorldInfo info) { return biomes; }
        };
    }

    private static org.bukkit.block.Biome biome(Holder<Biome> value) {
        return NativeRegistryEnumProjection.biome(value);
    }

    public static final class Prepared {
        private final LevelStem stem;
        private final org.bukkit.generator.ChunkGenerator generator;
        private final BiomeProvider biomeProvider;
        private volatile CraftWorld world;

        private Prepared(Holder<net.minecraft.world.level.dimension.DimensionType> type, ChunkGenerator nativeGenerator,
                         org.bukkit.generator.ChunkGenerator generator, BiomeProvider biomeProvider, WorldInfo info) {
            this.generator = generator;
            this.biomeProvider = biomeProvider;
            this.stem = new LevelStem(type, generator == null ? nativeGenerator
                    : new CustomChunkGenerator(this::world, info, nativeGenerator, generator));
        }

        public LevelStem stem() { return stem; }
        public org.bukkit.generator.ChunkGenerator generator() { return generator; }
        public BiomeProvider biomeProvider() { return biomeProvider; }
        public void bind(CraftWorld world) {
            if (this.world != null) throw new IllegalStateException("WORLD_GENERATOR_ALREADY_BOUND");
            this.world = Objects.requireNonNull(world, "world");
        }
        private CraftWorld world() {
            CraftWorld current = world;
            if (current == null) throw new IllegalStateException("WORLD_GENERATOR_BEFORE_WORLD_BINDING");
            return current;
        }
    }

    private record Snapshot(String name, UUID uid, World.Environment environment, long seed,
                            int minHeight, int maxHeight, BiomeProvider vanillaBiomeProvider) implements WorldInfo {
        @Override public String getName() { return name; }
        @Override public UUID getUID() { return uid; }
        @Override public World.Environment getEnvironment() { return environment; }
        @Override public long getSeed() { return seed; }
        @Override public int getMinHeight() { return minHeight; }
        @Override public int getMaxHeight() { return maxHeight; }
    }
}
