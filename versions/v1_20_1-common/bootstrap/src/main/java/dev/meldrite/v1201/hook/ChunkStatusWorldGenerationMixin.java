package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeBlockPopulation;
import dev.meldrite.v1201.compat.NativeWorldLifecycle;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.storage.WorldData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps generation callbacks and structure options on their owning world. */
@Mixin(ChunkStatus.class)
public abstract class ChunkStatusWorldGenerationMixin {
    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/chunk/ChunkGenerator;applyBiomeDecoration(Lnet/minecraft/world/level/WorldGenLevel;Lnet/minecraft/world/level/chunk/ChunkAccess;Lnet/minecraft/world/level/StructureManager;)V"),
            require = 1, allow = 1)
    private static void meldrite$populate(ChunkGenerator generator, WorldGenLevel access, ChunkAccess chunk,
            StructureManager structures, Operation<Void> original) {
        original.call(generator, access, chunk, structures);
        NativeBlockPopulation.populate(access, chunk);
    }

    @WrapOperation(method = "*", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/MinecraftServer;getWorldData()Lnet/minecraft/world/level/storage/WorldData;"),
            require = 1, allow = 1)
    private static WorldData meldrite$worldOptions(MinecraftServer server, Operation<WorldData> original,
            @Local(argsOnly = true) ServerLevel world) {
        var owned = NativeWorldLifecycle.data(world);
        return owned == null ? original.call(server) : owned.data();
    }
}
