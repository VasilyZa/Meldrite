package dev.meldrite.v1201.hook;

import com.google.common.base.Suppliers;
import dev.meldrite.v1201.compat.ChunkGeneratorBiomeAccess;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ChunkGenerator.class)
public abstract class ChunkGeneratorBiomeMixin implements ChunkGeneratorBiomeAccess {
    @Shadow @Final @Mutable protected BiomeSource biomeSource;
    @Shadow @Final @Mutable private Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStep;

    @Override public void meldrite$biomeSource(BiomeSource source) {
        biomeSource = java.util.Objects.requireNonNull(source, "source");
        ChunkGenerator generator = (ChunkGenerator) (Object) this;
        featuresPerStep = Suppliers.memoize(() -> FeatureSorter.buildFeaturesPerStep(
                List.copyOf(source.possibleBiomes()), biome -> generator.getBiomeGenerationSettings(biome).features(), true));
    }
}
