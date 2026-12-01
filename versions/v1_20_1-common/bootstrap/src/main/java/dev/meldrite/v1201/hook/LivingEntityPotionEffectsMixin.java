package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.meldrite.v1201.compat.NativeEffectEvents;
import java.util.Collection;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.event.entity.EntityPotionEffectEvent.Action;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityPotionEffectsMixin {
    @Shadow @Final private Map<MobEffect, MobEffectInstance> activeEffects;

    @WrapOperation(method = "addEatEffect", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;)Z"),
            require = 1, allow = 1)
    private boolean meldrite$food(LivingEntity entity, MobEffectInstance effect, Operation<Boolean> original) {
        return NativeEffectEvents.withCause(entity, Cause.FOOD, () -> original.call(entity, effect));
    }

    @Inject(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At(value = "INVOKE", target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
            cancellable = true, require = 1, allow = 1)
    private void meldrite$adding(MobEffectInstance incoming, Entity source,
                                 CallbackInfoReturnable<Boolean> callback) {
        if (!NativeEffectEvents.adding((LivingEntity) (Object) this, incoming, source)) callback.setReturnValue(false);
    }

    @WrapOperation(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/effect/MobEffectInstance;update(Lnet/minecraft/world/effect/MobEffectInstance;)Z"),
            require = 1, allow = 1)
    private boolean meldrite$updating(MobEffectInstance current, MobEffectInstance incoming,
                                      Operation<Boolean> original, @Local(argsOnly = true) Entity source) {
        return NativeEffectEvents.update((LivingEntity) (Object) this, current, incoming, source, original);
    }

    @Inject(method = "forceAddEffect", at = @At(value = "INVOKE",
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
            cancellable = true, require = 1, allow = 1)
    private void meldrite$forcing(MobEffectInstance incoming, Entity source, CallbackInfo callback) {
        if (!NativeEffectEvents.forcing((LivingEntity) (Object) this, incoming, source)) callback.cancel();
    }

    @Inject(method = "removeEffectNoUpdate", at = @At("HEAD"), cancellable = true, require = 1, allow = 1)
    private void meldrite$removing(MobEffect type, CallbackInfoReturnable<MobEffectInstance> callback) {
        MobEffectInstance current = activeEffects.get(type);
        if (current != null && !NativeEffectEvents.removing((LivingEntity) (Object) this,
                current, Action.REMOVED, Cause.UNKNOWN)) callback.setReturnValue(null);
    }

    @WrapOperation(method = "tickEffects", at = @At(value = "INVOKE",
            target = "Ljava/util/Set;iterator()Ljava/util/Iterator;"), require = 1, allow = 1)
    private Iterator<MobEffect> meldrite$expirationCursor(Set<MobEffect> keys,
                                                         Operation<Iterator<MobEffect>> original) {
        return NativeEffectEvents.available((LivingEntity) (Object) this)
                ? NativeEffectEvents.keys(activeEffects) : original.call(keys);
    }

    @WrapOperation(method = "tickEffects", at = @At(value = "INVOKE",
            target = "Ljava/util/Iterator;remove()V"), require = 1, allow = 1)
    private void meldrite$expiring(Iterator<MobEffect> iterator, Operation<Void> original,
            @Local MobEffectInstance current,
            @Share("meldrite$effectExpired") LocalBooleanRef removed) {
        boolean allowed = NativeEffectEvents.removing((LivingEntity) (Object) this,
                current, Action.REMOVED, Cause.EXPIRATION);
        removed.set(allowed);
        if (allowed) original.call(iterator);
    }

    @WrapOperation(method = "tickEffects", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;onEffectRemoved(Lnet/minecraft/world/effect/MobEffectInstance;)V"),
            require = 1, allow = 1)
    private void meldrite$expirationNotification(LivingEntity entity, MobEffectInstance current,
            Operation<Void> original, @Share("meldrite$effectExpired") LocalBooleanRef removed) {
        if (removed.get()) original.call(entity, current);
    }

    @WrapOperation(method = "removeAllEffects", at = @At(value = "INVOKE",
            target = "Ljava/util/Collection;iterator()Ljava/util/Iterator;"), require = 1, allow = 1)
    private Iterator<MobEffectInstance> meldrite$clearCursor(Collection<MobEffectInstance> values,
            Operation<Iterator<MobEffectInstance>> original,
            @Share("meldrite$effectEvents") LocalBooleanRef events) {
        events.set(NativeEffectEvents.available((LivingEntity) (Object) this));
        return events.get() ? NativeEffectEvents.values(activeEffects) : original.call(values);
    }

    @WrapOperation(method = "removeAllEffects", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;onEffectRemoved(Lnet/minecraft/world/effect/MobEffectInstance;)V"),
            require = 1, allow = 1)
    private void meldrite$clearing(LivingEntity entity, MobEffectInstance current, Operation<Void> original,
            @Share("meldrite$clearAllowed") LocalBooleanRef allowed,
            @Share("meldrite$clearedAny") LocalBooleanRef changed) {
        allowed.set(NativeEffectEvents.removing(entity, current, Action.CLEARED, Cause.UNKNOWN));
        if (allowed.get()) {
            original.call(entity, current);
            changed.set(true);
        }
    }

    @WrapOperation(method = "removeAllEffects", at = @At(value = "INVOKE",
            target = "Ljava/util/Iterator;remove()V"), require = 1, allow = 1)
    private void meldrite$clearCommit(Iterator<MobEffectInstance> iterator, Operation<Void> original,
            @Share("meldrite$clearAllowed") LocalBooleanRef allowed) {
        if (allowed.get()) original.call(iterator);
    }

    @ModifyReturnValue(method = "removeAllEffects", at = @At("RETURN"), require = 1)
    private boolean meldrite$clearResult(boolean original,
            @Share("meldrite$effectEvents") LocalBooleanRef events,
            @Share("meldrite$clearedAny") LocalBooleanRef changed) {
        return events.get() ? changed.get() : original;
    }
}
