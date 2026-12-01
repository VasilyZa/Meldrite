package dev.meldrite.v1201.compat;

import java.util.Objects;
import java.util.function.ToDoubleFunction;
import net.minecraft.world.level.biome.Biome;

/** Reads the active Loader's biome climate, including native biome modifications. */
public final class NativeBiomeValues {
    private static volatile ToDoubleFunction<Biome> downfallReader;

    private NativeBiomeValues() {}

    public static void bindDownfallReader(ToDoubleFunction<Biome> reader) {
        downfallReader = Objects.requireNonNull(reader, "reader");
    }

    public static float downfall(Biome biome) {
        var reader = downfallReader;
        if (reader == null) throw new IllegalStateException("Native biome climate has not been bound");
        return (float) reader.applyAsDouble(Objects.requireNonNull(biome, "biome"));
    }
}
