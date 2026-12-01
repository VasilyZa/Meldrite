package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDamageEvents;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageEventsMixin {
    @WrapMethod(method = "hurt")
    private boolean meldrite$damage(DamageSource source, float amount, Operation<Boolean> original) { return NativeDamageEvents.damage((LivingEntity) (Object) this, source, amount, original); }
    @Inject(method = "hurt", at = @At(value = "FIELD", target = "Lnet/minecraft/world/entity/LivingEntity;noActionTime:I", opcode = org.objectweb.asm.Opcodes.PUTFIELD), cancellable = true)
    private void meldrite$beforeSideEffects(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) { if (!NativeDamageEvents.beforeDamage((LivingEntity) (Object) this, source, amount)) callback.setReturnValue(false); }
    @ModifyConstant(method = "hurt", constant = @Constant(floatValue = 10F, ordinal = 0), require = 1)
    private float meldrite$cooldownThreshold(float vanilla) { return NativeEntityExtensions.state((LivingEntity) (Object) this).meldrite$getMaximumNoDamageTicks() / 2F; }
    @WrapOperation(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;isDamageSourceBlocked(Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean meldrite$deferShield(LivingEntity entity, DamageSource source, Operation<Boolean> original) { return NativeDamageEvents.active(entity, source) == null && original.call(entity, source); }
    @WrapOperation(method = "hurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurtHelmet(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private void meldrite$helmet(LivingEntity entity, DamageSource source, float amount, Operation<Void> original) { if (NativeDamageEvents.active(entity, source) == null) original.call(entity, source, amount); }
}
