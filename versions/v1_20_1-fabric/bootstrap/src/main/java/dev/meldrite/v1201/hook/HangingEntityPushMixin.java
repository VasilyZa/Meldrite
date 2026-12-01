package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.decoration.HangingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Preserves the Fabric target's Paper hanging-entity velocity behavior. */
@Mixin(HangingEntity.class)
public abstract class HangingEntityPushMixin {
    @Inject(method = "push", at = @At("HEAD"), cancellable = true)
    private void meldrite$ignoreVelocity(double x, double y, double z, CallbackInfo callback) {
        callback.cancel();
    }
}
