package dev.meldrite.v1201.hook;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.bukkit.craftbukkit.v1_20_R1.generator.CustomChunkGenerator;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Keeps noise settings when the native generator is wrapped by Bukkit callbacks. */
@Mixin(ChunkMap.class)
public abstract class ChunkGeneratorRandomStateMixin {
    @Shadow @Final private ChunkGenerator generator;
    @Shadow @Final private ServerLevel level;
    @Shadow @Final @Mutable private RandomState randomState;

    @ModifyArg(method = "<init>", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/ChunkGenerator;createState(Lnet/minecraft/core/HolderLookup;Lnet/minecraft/world/level/levelgen/RandomState;J)Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;"),
            index = 1, require = 1)
    private RandomState meldrite$wrappedNoise(RandomState original) {
        if (generator instanceof CustomChunkGenerator custom && custom.getDelegate() instanceof NoiseBasedChunkGenerator noise) {
            randomState = RandomState.create(noise.generatorSettings().value(),
                    level.registryAccess().lookupOrThrow(Registries.NOISE), level.getSeed());
            return randomState;
        }
        return original;
    }
}
