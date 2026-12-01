package org.bukkit.craftbukkit.v1_20_R1.generator;

import com.mojang.serialization.Codec;
import java.util.Objects;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;

/** Native biome source that asks a Bukkit BiomeProvider for every 4x4x4 sample. */
public final class CustomWorldChunkManager extends BiomeSource {
    private final WorldInfo worldInfo;
    private final BiomeProvider provider;
    private final Registry<Biome> registry;

    public CustomWorldChunkManager(WorldInfo worldInfo, BiomeProvider provider, Registry<Biome> registry) {
        this.worldInfo = Objects.requireNonNull(worldInfo, "worldInfo");
        this.provider = Objects.requireNonNull(provider, "provider");
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    @Override protected Codec<? extends BiomeSource> codec() { throw new UnsupportedOperationException("Custom biome sources are runtime-only"); }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return provider.getBiomes(worldInfo).stream().map(this::nativeBiome).filter(Objects::nonNull);
    }
    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        var point = CraftBiomeParameterPoint.createBiomeParameterPoint(sampler, sampler.sample(x, y, z));
        org.bukkit.block.Biome biome = provider.getBiome(worldInfo, x << 2, y << 2, z << 2, point);
        return nativeBiome(biome);
    }
    private Holder<Biome> nativeBiome(org.bukkit.block.Biome biome) {
        if (biome == null || biome == org.bukkit.block.Biome.CUSTOM) throw new IllegalArgumentException("BiomeProvider returned CUSTOM/null");
        var key = ResourceKey.create(Registries.BIOME, new ResourceLocation(biome.getKey().getNamespace(), biome.getKey().getKey()));
        return registry.getHolder(key).orElseThrow(() -> new IllegalArgumentException("Unknown native biome: " + biome.getKey()));
    }
}
