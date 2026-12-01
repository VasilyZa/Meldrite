package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.ForgeDamageEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ForgeHooks.class, remap = false)
public abstract class ForgeHooksDamageMixin {
    @WrapMethod(method = "onShieldBlock", require = 1)
    private static ShieldBlockEvent meldrite$shield(LivingEntity entity, DamageSource source, float amount,
            Operation<ShieldBlockEvent> original) {
        ShieldBlockEvent event = original.call(entity, source, amount);
        ForgeDamageEvents.shield(entity, source, event);
        return event;
    }

    @ModifyReturnValue(method = "onLivingHurt", at = @At("RETURN"), require = 1)
    private static float meldrite$damage(float result, LivingEntity entity, DamageSource source, float amount,
            @Local LivingHurtEvent event) {
        return ForgeDamageEvents.hurt(entity, source, amount, result, event.isCanceled());
    }
}
