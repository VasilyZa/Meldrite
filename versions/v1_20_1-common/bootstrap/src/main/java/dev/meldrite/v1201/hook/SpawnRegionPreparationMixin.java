package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeWorldSettings;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.progress.ChunkProgressListener;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(MinecraftServer.class)
public abstract class SpawnRegionPreparationMixin {
    @WrapMethod(method = "prepareLevels")
    private void meldrite$prepareSpawnRegion(ChunkProgressListener progress, Operation<Void> original) {
        // Keep vanilla's START ticket until its 441 ticking chunks have finished preparing.
        try (var preparation = NativeWorldSettings.prepareSpawnRegion(((MinecraftServer) (Object) this).overworld())) {
            original.call(progress);
        }
    }
}
