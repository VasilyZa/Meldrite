package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDeathEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Slice;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
public abstract class LivingEntityDeathEventsMixin {
    @WrapMethod(method = "die", require = 1)
    private void meldrite$deathScope(DamageSource source, Operation<Void> original) {
        NativeDeathEvents.die((LivingEntity) (Object) this, source, original);
    }

    @WrapMethod(method = "hurt", require = 1)
    private boolean meldrite$deathSoundScope(DamageSource source, float amount, Operation<Boolean> original) {
        return NativeDeathEvents.hurt((LivingEntity) (Object) this, source, amount, original);
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;playSound(Lnet/minecraft/sounds/SoundEvent;FF)V"),
            slice = @Slice(from = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;getDeathSound()Lnet/minecraft/sounds/SoundEvent;"),
                    to = @At(value = "INVOKE",
                            target = "Lnet/minecraft/world/entity/LivingEntity;die(Lnet/minecraft/world/damagesource/DamageSource;)V")),
            require = 1)
    private void meldrite$deferDeathSound(LivingEntity entity, SoundEvent sound, float volume,
                                         float pitch, Operation<Void> original) {
        if (!NativeDeathEvents.deferDeathSound(entity, sound, volume, pitch, original)) {
            original.call(entity, sound, volume, pitch);
        }
    }

    @WrapOperation(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;dropAllDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;)V"),
            require = 1)
    private void meldrite$deathLoot(LivingEntity entity, DamageSource source, Operation<Void> original) {
        NativeDeathEvents.loot(entity, source, original);
    }

    @Inject(method = "die", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/LivingEntity;dropAllDeathLoot(Lnet/minecraft/world/damagesource/DamageSource;)V",
            shift = At.Shift.AFTER), cancellable = true, require = 1)
    private void meldrite$stopCancelledDeath(DamageSource source, CallbackInfo callback) {
        if (NativeDeathEvents.stopDeath((LivingEntity) (Object) this)) callback.cancel();
    }

    @WrapOperation(method = "dropExperience", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/ExperienceOrb;award(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/phys/Vec3;I)V"),
            require = 1)
    private void meldrite$deferDeathExperience(ServerLevel world, Vec3 position, int amount,
                                               Operation<Void> original) {
        if (!NativeDeathEvents.deferExperience((LivingEntity) (Object) this, world, position, amount, original)) {
            original.call(world, position, amount);
        }
    }
}
