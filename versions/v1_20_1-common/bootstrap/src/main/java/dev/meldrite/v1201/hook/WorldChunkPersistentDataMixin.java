package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeChunkPersistentDataAccess;
import dev.meldrite.v1201.compat.NativeChunkPopulationAccess;
import dev.meldrite.v1201.compat.NativeBlockPopulation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelChunk.class)
public abstract class WorldChunkPersistentDataMixin {
    @Inject(method = "<init>(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/level/chunk/ProtoChunk;Lnet/minecraft/world/level/chunk/LevelChunk$PostLoadProcessor;)V", at = @At("RETURN"))
    private void meldrite$copyPersistentData(ServerLevel world, ProtoChunk proto, LevelChunk.PostLoadProcessor entityLoader, CallbackInfo callback) {
        var source = ((NativeChunkPersistentDataAccess) proto).meldrite$getPersistentDataContainer();
        ((NativeChunkPersistentDataAccess) this).meldrite$getPersistentDataContainer().putAll(source.getTagsCloned());
        ((NativeChunkPopulationAccess) this).meldrite$setLegacyPopulationState(
                ((NativeChunkPopulationAccess) proto).meldrite$getLegacyPopulationState());
    }

    @Inject(method = "postProcessGeneration", at = @At("HEAD"))
    private void meldrite$populateBeforeTicking(CallbackInfo callback) {
        NativeBlockPopulation.populateLegacy((LevelChunk) (Object) this);
    }
}
