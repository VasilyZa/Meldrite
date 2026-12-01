package org.bukkit.craftbukkit.v1_20_R1.generator;

import java.util.function.Function;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSource;

/** Stable extension point used by Bukkit's custom generator bridge. */
public abstract class InternalChunkGenerator extends net.minecraft.world.level.chunk.ChunkGenerator {
    protected InternalChunkGenerator(BiomeSource source, Function<Holder<Biome>, BiomeGenerationSettings> settings) {
        super(source, settings);
    }
}
