package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativePotionEvents;
import dev.meldrite.v1201.compat.NativeEffectEvents;
import it.unimi.dsi.fastutil.ints.Int2IntFunction;
import java.util.List;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ThrownPotion.class)
public abstract class PotionSplashEventsMixin {
    @ModifyExpressionValue(method = "onHit", at = @At(value = "INVOKE",
            target = "Ljava/util/List;isEmpty()Z", ordinal = 1), require = 1, allow = 1)
    private boolean meldrite$emptySplash(boolean empty) {
        return empty && !NativePotionEvents.requiresEmptySplash((ThrownPotion) (Object) this);
    }

    @WrapOperation(method = "applySplash", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;getEntitiesOfClass(Ljava/lang/Class;Lnet/minecraft/world/phys/AABB;)Ljava/util/List;"),
            require = 1, allow = 1)
    private List<LivingEntity> meldrite$targets(Level world, Class<LivingEntity> type, AABB box,
            Operation<List<LivingEntity>> original, @Local(argsOnly = true) Entity directHit,
            @Share("meldrite$potionSplash") LocalRef<NativePotionEvents.Splash> selection) {
        List<LivingEntity> nearby = original.call(world, type, box);
        var splash = NativePotionEvents.splash((ThrownPotion) (Object) this, directHit, nearby);
        selection.set(splash);
        return splash == null ? nearby : splash.entities();
    }

    @WrapOperation(method = "applySplash", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;isAffectedByPotions()Z"), require = 1, allow = 1)
    private boolean meldrite$eligible(LivingEntity target, Operation<Boolean> original,
            @Share("meldrite$potionSplash") LocalRef<NativePotionEvents.Splash> selection) {
        var splash = selection.get();
        return splash == null ? original.call(target) : splash.current(target);
    }

    @WrapOperation(method = "applySplash", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/projectile/ThrownPotion;distanceToSqr(Lnet/minecraft/world/entity/Entity;)D"),
            require = 1, allow = 1)
    private double meldrite$selectedRange(ThrownPotion potion, Entity target, Operation<Double> original,
            @Share("meldrite$potionSplash") LocalRef<NativePotionEvents.Splash> selection) {
        return selection.get() == null ? original.call(potion, target) : 0;
    }

    @WrapOperation(method = "applySplash", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/effect/MobEffect;applyInstantenousEffect(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/LivingEntity;ID)V"),
            require = 1, allow = 1)
    private void meldrite$instant(MobEffect effect, Entity source, Entity owner, LivingEntity target,
            int amplifier, double intensity, Operation<Void> original,
            @Share("meldrite$potionSplash") LocalRef<NativePotionEvents.Splash> selection) {
        var splash = selection.get();
        if (NativePotionEvents.effectAllowed((ThrownPotion) (Object) this, target, effect, splash)) {
            original.call(effect, source, owner, target, amplifier,
                    splash == null ? intensity : splash.intensity(target));
        }
    }

    @WrapOperation(method = "applySplash", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/effect/MobEffectInstance;mapDuration(Lit/unimi/dsi/fastutil/ints/Int2IntFunction;)I"),
            require = 1, allow = 1)
    private int meldrite$duration(MobEffectInstance effect, Int2IntFunction duration, Operation<Integer> original,
            @Local LivingEntity target,
            @Share("meldrite$potionSplash") LocalRef<NativePotionEvents.Splash> selection) {
        var splash = selection.get();
        if (splash == null) return original.call(effect, duration);
        double intensity = splash.intensity(target);
        Int2IntFunction selected = value -> (int) (intensity * value + 0.5);
        return original.call(effect, selected);
    }

    @WrapOperation(method = "applySplash", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z"),
            require = 1, allow = 1)
    private boolean meldrite$lasting(LivingEntity target, MobEffectInstance effect, Entity source,
            Operation<Boolean> original,
            @Share("meldrite$potionSplash") LocalRef<NativePotionEvents.Splash> selection) {
        return NativePotionEvents.effectAllowed((ThrownPotion) (Object) this, target, effect.getEffect(), selection.get())
                && NativeEffectEvents.withCause(target, Cause.POTION_SPLASH,
                        () -> original.call(target, effect, source));
    }

    @WrapOperation(method = "makeAreaOfEffectCloud", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1, allow = 1)
    private boolean meldrite$cloud(Level world, Entity entity, Operation<Boolean> original) {
        return NativePotionEvents.cloud((ThrownPotion) (Object) this, (AreaEffectCloud) entity)
                && original.call(world, entity);
    }
}
