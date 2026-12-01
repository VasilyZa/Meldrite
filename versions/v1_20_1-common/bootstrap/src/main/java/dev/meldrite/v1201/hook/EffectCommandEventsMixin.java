package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEffectEvents;
import net.minecraft.server.commands.EffectCommands;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(EffectCommands.class)
public abstract class EffectCommandEventsMixin {
    @WrapOperation(method = "giveEffect", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"),
            require = 1, allow = 1)
    private static boolean meldrite$give(LivingEntity entity, MobEffectInstance effect, Entity source,
                                         Operation<Boolean> original) {
        return NativeEffectEvents.withCause(entity, Cause.COMMAND, () -> original.call(entity, effect, source));
    }

    @WrapOperation(method = "clearEffects", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;removeAllEffects()Z"), require = 1, allow = 1)
    private static boolean meldrite$clear(LivingEntity entity, Operation<Boolean> original) {
        return NativeEffectEvents.withCause(entity, Cause.COMMAND, () -> original.call(entity));
    }

    @WrapOperation(method = "clearEffect", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;removeEffect(Lnet/minecraft/world/effect/MobEffect;)Z"),
            require = 1, allow = 1)
    private static boolean meldrite$remove(LivingEntity entity, MobEffect effect, Operation<Boolean> original) {
        return NativeEffectEvents.withCause(entity, Cause.COMMAND, () -> original.call(entity, effect));
    }
}
