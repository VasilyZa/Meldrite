package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.server.level.ServerLevel$EntityCallbacks")
public abstract class ServerEntityTrackingMixin {
    // One callback object per world. Native EntityLookup inserts before start and removes after end.
    @Unique private long meldrite$lastTrackingOrder;

    @Inject(method = "onTrackingStart(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
    private void meldrite$startTracking(Entity entity, CallbackInfo result) {
        NativeEntityExtensions.state(entity).meldrite$setTrackingOrder(++meldrite$lastTrackingOrder);
        NativeEntityExtensions.tracking(entity, true);
    }
    @Inject(method = "onTrackingEnd(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"))
    private void meldrite$stopTracking(Entity entity, CallbackInfo result) { NativeEntityExtensions.tracking(entity, false); }
}
