package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.perf.TrackingBatch;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ChunkMap.class)
public abstract class TrackingPerformanceMixin {
    @Shadow @Final private ServerLevel level;
    @WrapMethod(method = "tick()V")
    private void meldrite$trackingBatch(Operation<Void> original) {
        TrackingBatch.run((ChunkMap) (Object) this, level.players(), () -> original.call());
    }
}
