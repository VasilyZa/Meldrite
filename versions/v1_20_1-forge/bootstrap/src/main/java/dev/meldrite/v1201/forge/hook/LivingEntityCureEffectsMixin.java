package dev.meldrite.v1201.forge.hook;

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
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MilkBucketItem;
import org.bukkit.event.entity.EntityPotionEffectEvent.Action;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps Forge's curative-item predicate and Remove event ahead of Bukkit's decision. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityCureEffectsMixin {
    @Shadow @Final private Map<MobEffect, MobEffectInstance> activeEffects;

    @WrapOperation(method = "curePotionEffects", remap = false, at = @At(value = "INVOKE",
            target = "Ljava/util/Collection;iterator()Ljava/util/Iterator;"), require = 1, allow = 1)
    private Iterator<MobEffectInstance> meldrite$cureCursor(Collection<MobEffectInstance> values,
            Operation<Iterator<MobEffectInstance>> original,
            @Share("meldrite$cureEvents") LocalBooleanRef events) {
        events.set(NativeEffectEvents.available((LivingEntity) (Object) this));
        return events.get() ? NativeEffectEvents.values(activeEffects) : original.call(values);
    }

    @WrapOperation(method = "curePotionEffects", remap = false, at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;onEffectRemoved(Lnet/minecraft/world/effect/MobEffectInstance;)V",
            remap = true), require = 1, allow = 1)
    private void meldrite$curing(LivingEntity entity, MobEffectInstance effect, Operation<Void> original,
            @Local(argsOnly = true) ItemStack curativeItem,
            @Share("meldrite$cureAllowed") LocalBooleanRef allowed,
            @Share("meldrite$curedAny") LocalBooleanRef changed) {
        Cause cause = curativeItem.getItem() instanceof MilkBucketItem ? Cause.MILK : Cause.UNKNOWN;
        allowed.set(NativeEffectEvents.removing(entity, effect, Action.CLEARED, cause));
        if (allowed.get()) {
            original.call(entity, effect);
            changed.set(true);
        }
    }

    @WrapOperation(method = "curePotionEffects", remap = false, at = @At(value = "INVOKE",
            target = "Ljava/util/Iterator;remove()V"), require = 1, allow = 1)
    private void meldrite$cureCommit(Iterator<MobEffectInstance> iterator, Operation<Void> original,
            @Share("meldrite$cureAllowed") LocalBooleanRef allowed) {
        if (allowed.get()) original.call(iterator);
    }

    @WrapOperation(method = "curePotionEffects", remap = false, at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/entity/LivingEntity;effectsDirty:Z", remap = true), require = 1, allow = 1)
    private void meldrite$cureDirty(LivingEntity entity, boolean dirty, Operation<Void> original,
            @Share("meldrite$cureAllowed") LocalBooleanRef allowed) {
        if (allowed.get()) original.call(entity, dirty);
    }

    @ModifyReturnValue(method = "curePotionEffects", remap = false, at = @At("RETURN"), require = 1)
    private boolean meldrite$cureResult(boolean original,
            @Share("meldrite$cureEvents") LocalBooleanRef events,
            @Share("meldrite$curedAny") LocalBooleanRef changed) {
        return events.get() ? changed.get() : original;
    }
}
