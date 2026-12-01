package dev.meldrite.v1201.compat;

import net.minecraft.world.level.biome.BiomeSource;

/** Installs a plugin biome source on a private, newly decoded native generator. */
public interface ChunkGeneratorBiomeAccess {
    void meldrite$biomeSource(BiomeSource source);
}
