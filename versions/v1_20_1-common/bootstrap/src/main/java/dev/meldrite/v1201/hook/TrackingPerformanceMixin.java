package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.perf.PerformanceSettings;
import dev.meldrite.v1201.perf.TrackingBatch;
import java.util.List;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(ChunkMap.class)
public abstract class TrackingPerformanceMixin {
    @WrapMethod(method = "tick()V")
    private void meldrite$trackingBatch(Operation<Void> original) {
        TrackingBatch.run(() -> original.call());
    }

    // A mod replacing the second pass needs no snapshot. Leave the first pass and sendChanges intact.
    @ModifyArg(method = "tick()V", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/server/level/ChunkMap$TrackedEntity;updatePlayers(Ljava/util/List;)V"),
            index = 0, require = 0)
    private List<ServerPlayer> meldrite$prepareTracking(List<ServerPlayer> moved) {
        if (PerformanceSettings.TRACKING) TrackingBatch.prepare((ChunkMap) (Object) this, moved);
        return moved;
    }
}
