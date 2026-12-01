package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeEffectEvents;
import dev.meldrite.v1201.compat.NativeResurrectionEvents;
import net.minecraft.advancements.critereon.UsedTotemTrigger;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityResurrectionEventsMixin {
    @WrapMethod(method = "checkTotemDeathProtection", require = 1)
    private boolean meldrite$resurrectionScope(DamageSource source, Operation<Boolean> original) {
        return NativeResurrectionEvents.check((LivingEntity) (Object) this, source, original);
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;checkTotemDeathProtection(Lnet/minecraft/world/damagesource/DamageSource;)Z"),
            require = 1)
    private boolean meldrite$resurrectionFromHurt(LivingEntity entity, DamageSource source,
            Operation<Boolean> original, @Cancellable CallbackInfoReturnable<Boolean> callback) {
        var result = NativeResurrectionEvents.fromHurt(entity, source, original);
        // Damage was already applied. Stop the obsolete death continuation after a callback change.
        if (result.interrupted()) callback.setReturnValue(true);
        return result.protectedByTotem();
    }

    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;getItemInHand(Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1)
    private ItemStack meldrite$resurrectionHand(LivingEntity entity, InteractionHand hand,
                                                Operation<ItemStack> original) {
        ItemStack stack = original.call(entity, hand);
        NativeResurrectionEvents.hand(entity, hand, stack);
        return stack;
    }

    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ItemStack;shrink(I)V"), require = 1)
    private void meldrite$deferTotemConsumption(ItemStack stack, int amount, Operation<Void> original) {
        NativeResurrectionEvents.consume((LivingEntity) (Object) this, stack, amount, original);
    }

    // Both locked 1.20.1 jars first load slot 2 at the selected-copy null check after the hand loop.
    @ModifyVariable(method = "checkTotemDeathProtection", index = 2,
            at = @At(value = "LOAD", ordinal = 0), require = 1, allow = 1)
    private ItemStack meldrite$resurrectionDecision(ItemStack selected) {
        return NativeResurrectionEvents.decide((LivingEntity) (Object) this, selected);
    }

    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/advancements/critereon/UsedTotemTrigger;trigger(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 1)
    private void meldrite$resurrectionCriterion(UsedTotemTrigger trigger, ServerPlayer player, ItemStack stack,
            Operation<Void> original, @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeResurrectionEvents.statistic(player, () -> original.call(trigger, player, stack))) {
            callback.setReturnValue(false);
        }
    }

    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"), require = 1)
    private void meldrite$resurrectionHealth(LivingEntity entity, float health,
            Operation<Void> original, @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeResurrectionEvents.valid(entity)) {
            callback.setReturnValue(false);
            return;
        }
        original.call(entity, health);
        if (!NativeResurrectionEvents.healthApplied(entity)) callback.setReturnValue(false);
    }

    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;removeAllEffects()Z"), require = 1)
    private boolean meldrite$resurrectionClearEffects(LivingEntity entity,
            Operation<Boolean> original, @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeResurrectionEvents.valid(entity)) {
            callback.setReturnValue(false);
            return false;
        }
        boolean result = NativeEffectEvents.withCause(entity, Cause.TOTEM, () -> original.call(entity));
        if (!NativeResurrectionEvents.valid(entity)) callback.setReturnValue(false);
        return result;
    }

    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"),
            require = 3, allow = 3)
    private boolean meldrite$resurrectionAddEffect(LivingEntity entity, MobEffectInstance effect,
            Operation<Boolean> original, @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeResurrectionEvents.valid(entity)) {
            callback.setReturnValue(false);
            return false;
        }
        boolean result = NativeEffectEvents.withCause(entity, Cause.TOTEM, () -> original.call(entity, effect));
        if (!NativeResurrectionEvents.valid(entity)) callback.setReturnValue(false);
        return result;
    }

    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;broadcastEntityEvent(Lnet/minecraft/world/entity/Entity;B)V"), require = 1)
    private void meldrite$resurrectionSignal(Level world, Entity entity, byte signal,
            Operation<Void> original, @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeResurrectionEvents.valid((LivingEntity) entity)) {
            callback.setReturnValue(false);
            return;
        }
        original.call(world, entity, signal);
        if (!NativeResurrectionEvents.valid((LivingEntity) entity)) callback.setReturnValue(false);
    }
}
