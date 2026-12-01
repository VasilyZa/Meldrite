package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ForgeDamageEvents;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.WalkAnimationState;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageEventsMixin {
    @WrapMethod(method = "hurt", require = 1)
    private boolean meldrite$damage(DamageSource source, float amount, Operation<Boolean> original) {
        return ForgeDamageEvents.damage((LivingEntity) (Object) this, source, amount, original);
    }

    @Inject(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;actuallyHurt(Lnet/minecraft/world/damagesource/DamageSource;F)V",
            shift = At.Shift.AFTER), cancellable = true, require = 2)
    private void meldrite$cancelAcceptedDamage(DamageSource source, float amount, CallbackInfoReturnable<Boolean> callback) {
        if (ForgeDamageEvents.cancelled((LivingEntity) (Object) this, source)) callback.setReturnValue(false);
    }

    @ModifyConstant(method = "hurt", constant = @Constant(floatValue = 10F, ordinal = 0), require = 1)
    private float meldrite$cooldown(float original) {
        return NativeEntityExtensions.state((LivingEntity) (Object) this).meldrite$getMaximumNoDamageTicks() / 2F;
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;stopSleeping()V"), require = 1)
    private void meldrite$deferWake(LivingEntity entity, Operation<Void> original) {
        ForgeDamageEvents.defer(entity, () -> original.call(entity));
    }

    @WrapOperation(method = "hurt", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LivingEntity;noActionTime:I"), require = 1)
    private void meldrite$deferActionTimer(LivingEntity entity, int value, Operation<Void> original) {
        ForgeDamageEvents.defer(entity, () -> original.call(entity, value));
    }

    @WrapOperation(method = "hurt", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LivingEntity;lastHurt:F"), require = 2)
    private void meldrite$deferLastDamage(LivingEntity entity, float value, Operation<Void> original) {
        ForgeDamageEvents.defer(entity, () -> original.call(entity, value));
    }

    @WrapOperation(method = "hurt", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LivingEntity;invulnerableTime:I"), require = 1)
    private void meldrite$deferInvulnerability(LivingEntity entity, int value, Operation<Void> original) {
        ForgeDamageEvents.defer(entity, () -> original.call(entity, value));
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/WalkAnimationState;setSpeed(F)V"), require = 1)
    private void meldrite$deferWalkAnimation(WalkAnimationState animation, float speed, Operation<Void> original) {
        ForgeDamageEvents.defer((LivingEntity) (Object) this, () -> original.call(animation, speed));
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtCurrentlyUsedShield(F)V"), require = 1)
    private void meldrite$deferShield(LivingEntity entity, float amount, Operation<Void> original) {
        ForgeDamageEvents.shieldDamage(entity, amount, original);
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;blockUsingShield(Lnet/minecraft/world/entity/LivingEntity;)V"), require = 1)
    private void meldrite$deferShieldHit(LivingEntity entity, LivingEntity attacker, Operation<Void> original) {
        ForgeDamageEvents.shieldHit(entity, attacker, original);
    }

    @ModifyVariable(method = "hurt", at = @At("LOAD"), ordinal = 0, require = 1)
    private boolean meldrite$acceptedShield(boolean original) {
        return ForgeDamageEvents.shielded((LivingEntity) (Object) this, original);
    }

    @ModifyVariable(method = "hurt", at = @At("LOAD"), ordinal = 2, require = 1)
    private float meldrite$acceptedBlockedDamage(float original) {
        return ForgeDamageEvents.blockedDamage((LivingEntity) (Object) this, original);
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtHelmet(Lnet/minecraft/world/damagesource/DamageSource;F)V"), require = 1)
    private void meldrite$helmet(LivingEntity entity, DamageSource source, float amount, Operation<Void> original) {
        if (!ForgeDamageEvents.equipmentApplied(entity, source)) original.call(entity, source, amount);
    }
}
