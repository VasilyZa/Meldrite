package org.bukkit.craftbukkit.v1_20_R1.generator;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.bukkit.World;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;

/** WorldInfo backed by a live native ServerWorld during terrain generation. */
public final class CraftWorldInfo implements WorldInfo {
    private final ServerLevel world;
    private final ChunkGenerator generator;
    private final String name;
    private final UUID uid;
    private final World.Environment environment;

    public CraftWorldInfo(ServerLevel world, World.Environment environment) {
        this(world, environment, world.getChunkSource().getGenerator());
    }

    public CraftWorldInfo(ServerLevel world, World.Environment environment, ChunkGenerator generator) {
        this.world = Objects.requireNonNull(world, "world");
        this.generator = Objects.requireNonNull(generator, "generator");
        this.name = world.getLevelData() instanceof net.minecraft.world.level.storage.ServerLevelData properties
                ? properties.getLevelName() : world.dimension().location().toString();
        org.bukkit.craftbukkit.v1_20_R1.CraftWorld bukkitWorld = dev.meldrite.v1201.compat.NativeEntityExtensions.world(world);
        this.uid = bukkitWorld.getUID();
        this.environment = Objects.requireNonNull(environment, "environment");
    }

    public ServerLevel getHandle() { return world; }
    public ChunkGenerator getChunkGenerator() { return generator; }
    @Override public String getName() { return name; }
    @Override public UUID getUID() { return uid; }
    @Override public World.Environment getEnvironment() { return environment; }
    @Override public long getSeed() { return world.getSeed(); }
    @Override public int getMinHeight() { return world.getMinBuildHeight(); }
    @Override public int getMaxHeight() { return world.dimensionType().minY() + world.dimensionType().height(); }

    @Override public BiomeProvider vanillaBiomeProvider() {
        BiomeSource source = generator.getBiomeSource();
        List<org.bukkit.block.Biome> possible = source.possibleBiomes().stream().map(CraftWorldInfo::bukkitBiome).distinct().toList();
        return new BiomeProvider() {
            @Override public org.bukkit.block.Biome getBiome(WorldInfo ignored, int x, int y, int z) {
                return bukkitBiome(source.getNoiseBiome(x >> 2, y >> 2, z >> 2, world.getChunkSource().randomState().sampler()));
            }
            @Override public List<org.bukkit.block.Biome> getBiomes(WorldInfo ignored) { return possible; }
        };
    }

    private static org.bukkit.block.Biome bukkitBiome(Holder<Biome> entry) {
        return dev.meldrite.v1201.compat.NativeRegistryEnumProjection.biome(entry);
    }
}
