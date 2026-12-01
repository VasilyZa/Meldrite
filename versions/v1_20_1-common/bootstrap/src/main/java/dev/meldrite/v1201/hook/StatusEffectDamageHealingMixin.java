package dev.meldrite.v1201.hook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDamageEvents;
import dev.meldrite.v1201.compat.NativeFoodEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(MobEffect.class)
public abstract class StatusEffectDamageHealingMixin {
    @WrapOperation(method = "applyEffectTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/food/FoodData;eat(IF)V"), require = 1)
    private void meldrite$saturation(FoodData food, int nutrition, float saturation, Operation<Void> original,
            LivingEntity entity, int amplifier) {
        NativeFoodEvents.applySaturation(food, nutrition, saturation, entity, original);
    }

    @WrapOperation(method = {"applyEffectTick", "applyInstantenousEffect"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;heal(F)V"))
    private void meldrite$reason(LivingEntity entity, float amount, Operation<Void> original) {
        var reason = (Object) this == MobEffects.REGENERATION ? org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.MAGIC_REGEN : org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.MAGIC;
        NativeDamageEvents.withHealReason(reason, () -> original.call(entity, amount));
    }
    @WrapOperation(method = "applyEffectTick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;hurt(Lnet/minecraft/world/damagesource/DamageSource;F)Z"))
    private boolean meldrite$poison(LivingEntity entity, DamageSource source, float amount, Operation<Boolean> original) {
        if ((Object) this == MobEffects.POISON) {
            source = new DamageSource(source.typeHolder()); ((dev.meldrite.v1201.compat.PaperDamageSourceAccess) source).meldrite$setPoison();
        }
        return original.call(entity, source, amount);
    }
}
