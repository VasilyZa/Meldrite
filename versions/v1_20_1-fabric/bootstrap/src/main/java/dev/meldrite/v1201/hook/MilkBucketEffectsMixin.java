package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEffectEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.MilkBucketItem;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(MilkBucketItem.class)
public abstract class MilkBucketEffectsMixin {
    @WrapOperation(method = "finishUsingItem", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;removeAllEffects()Z"), require = 1, allow = 1)
    private boolean meldrite$milk(LivingEntity entity, Operation<Boolean> original) {
        return NativeEffectEvents.withCause(entity, Cause.MILK, () -> original.call(entity));
    }
}
