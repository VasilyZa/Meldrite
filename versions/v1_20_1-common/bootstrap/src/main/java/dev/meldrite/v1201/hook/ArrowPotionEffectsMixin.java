package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEffectEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Arrow;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Arrow.class)
public abstract class ArrowPotionEffectsMixin {
    @WrapOperation(method = "doPostHurtEffects", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"),
            require = 2, allow = 2)
    private boolean meldrite$arrow(LivingEntity entity, MobEffectInstance effect, Entity source,
                                    Operation<Boolean> original) {
        return NativeEffectEvents.withCause(entity, Cause.ARROW, () -> original.call(entity, effect, source));
    }
}
