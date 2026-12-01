package dev.meldrite.v1201.hook;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(HangingEntity.class)
public abstract class HangingEntityEventsMixin {
    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/HangingEntity;discard()V"), cancellable = true)
    private void meldrite$physics(CallbackInfo callback) {
        var entity = (HangingEntity) (Object) this; var cause = entity.level().getBlockState(entity.blockPosition()).isAir() ? HangingBreakEvent.RemoveCause.PHYSICS : HangingBreakEvent.RemoveCause.OBSTRUCTION;
        if (!dev.meldrite.v1201.compat.NativeDecorationEvents.canBreak(entity, null, cause)) callback.cancel();
    }
    @Inject(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/HangingEntity;kill()V"), cancellable = true)
    private void meldrite$damage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        var entity = (HangingEntity) (Object) this;
        var cause = source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) ? HangingBreakEvent.RemoveCause.EXPLOSION : (source.getDirectEntity() != null || source.getEntity() != null) ? HangingBreakEvent.RemoveCause.ENTITY : HangingBreakEvent.RemoveCause.DEFAULT;
        if (!dev.meldrite.v1201.compat.NativeDecorationEvents.canBreak(entity, source, cause)) callback.setReturnValue(true);
    }
    @Inject(method = "move", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/HangingEntity;kill()V"), cancellable = true)
    private void meldrite$move(MoverType type, Vec3 movement, CallbackInfo callback) { if (!dev.meldrite.v1201.compat.NativeDecorationEvents.canBreak((HangingEntity) (Object) this, null, HangingBreakEvent.RemoveCause.PHYSICS)) callback.cancel(); }
    @Inject(method = "push", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/decoration/HangingEntity;kill()V"), cancellable = true)
    private void meldrite$velocity(double x, double y, double z, CallbackInfo callback) {
        if (!dev.meldrite.v1201.compat.NativeDecorationEvents.canBreak((HangingEntity) (Object) this,
                null, HangingBreakEvent.RemoveCause.PHYSICS)) callback.cancel();
    }
}
