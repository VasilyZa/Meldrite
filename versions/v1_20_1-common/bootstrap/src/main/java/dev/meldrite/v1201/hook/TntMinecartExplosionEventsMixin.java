package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeExplosionEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecartTNT.class)
public abstract class TntMinecartExplosionEventsMixin {
    @Shadow private int fuse;
    @Unique private boolean meldrite$primeCancelled;

    @WrapMethod(method = "explode(Lnet/minecraft/world/damagesource/DamageSource;D)V", require = 1)
    private void meldrite$explosionScope(DamageSource damage, double velocity, Operation<Void> original) {
        boolean previous = meldrite$primeCancelled;
        meldrite$primeCancelled = false;
        try {
            original.call(damage, velocity);
        } finally {
            meldrite$primeCancelled = previous;
        }
    }

    @WrapOperation(method = "explode(Lnet/minecraft/world/damagesource/DamageSource;D)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
            require = 1)
    private Explosion meldrite$prime(Level level, Entity source, DamageSource damage,
            ExplosionDamageCalculator calculator, double x, double y, double z, float radius, boolean fire,
            Level.ExplosionInteraction interaction, Operation<Explosion> original) {
        int previousFuse = fuse;
        var prime = NativeExplosionEvents.prime(source, radius, fire);
        meldrite$primeCancelled = prime.cancelled() || fuse != previousFuse;
        if (meldrite$primeCancelled) {
            if (!source.isRemoved() && fuse == previousFuse) fuse = -1;
            return null;
        }
        return original.call(level, source, damage, calculator, x, y, z, prime.radius(), prime.fire(), interaction);
    }

    @Inject(method = "explode(Lnet/minecraft/world/damagesource/DamageSource;D)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/vehicle/MinecartTNT;discard()V"), cancellable = true, require = 1)
    private void meldrite$retainCancelledCart(DamageSource source, double velocity, CallbackInfo callback) {
        if (meldrite$primeCancelled) callback.cancel();
    }
}
