package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDamageEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps modifier previews free of native equipment damage and duplicate resistance. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamagePreviewMixin {
    @WrapOperation(method = "getDamageAfterArmorAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hurtArmor(Lnet/minecraft/world/damagesource/DamageSource;F)V"))
    private void meldrite$previewArmor(LivingEntity entity, DamageSource source, float amount, Operation<Void> original) {
        if (!NativeDamageEvents.preview(entity)) original.call(entity, source, amount);
    }

    @WrapOperation(method = "getDamageAfterMagicAbsorb", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z"))
    private boolean meldrite$separateResistance(LivingEntity entity, MobEffect effect, Operation<Boolean> original) {
        return !(effect == MobEffects.DAMAGE_RESISTANCE && NativeDamageEvents.previewMagic(entity))
                && original.call(entity, effect);
    }
}
