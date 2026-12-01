package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeProjectileEvents;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.LlamaSpit;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.phys.HitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Wraps accepted native collisions, including Forge's arrow-piercing branches. */
public final class ProjectileImpactDispatchMixin {
    private ProjectileImpactDispatchMixin() { }

    @Mixin(AbstractArrow.class)
    public abstract static class Arrow {
        @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
                "Lnet/minecraft/world/entity/projectile/AbstractArrow;onHit(Lnet/minecraft/world/phys/HitResult;)V"),
                require = 1, allow = 2)
        private void meldrite$impact(AbstractArrow projectile, HitResult hit, Operation<Void> original) {
            NativeProjectileEvents.collide(projectile, hit, () -> original.call(projectile, hit));
        }
    }

    @Mixin(AbstractHurtingProjectile.class)
    public abstract static class Hurting {
        @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
                "Lnet/minecraft/world/entity/projectile/AbstractHurtingProjectile;onHit(Lnet/minecraft/world/phys/HitResult;)V"),
                require = 1, allow = 1)
        private void meldrite$impact(AbstractHurtingProjectile projectile, HitResult hit, Operation<Void> original) {
            NativeProjectileEvents.collide(projectile, hit, () -> original.call(projectile, hit));
        }
    }

    @Mixin(ThrowableProjectile.class)
    public abstract static class Throwable {
        @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
                "Lnet/minecraft/world/entity/projectile/ThrowableProjectile;onHit(Lnet/minecraft/world/phys/HitResult;)V"),
                require = 1, allow = 1)
        private void meldrite$impact(ThrowableProjectile projectile, HitResult hit, Operation<Void> original) {
            NativeProjectileEvents.collide(projectile, hit, () -> original.call(projectile, hit));
        }
    }

    @Mixin(FishingHook.class)
    public abstract static class Fishing {
        @WrapOperation(method = "checkCollision", at = @At(value = "INVOKE", target =
                "Lnet/minecraft/world/entity/projectile/FishingHook;onHit(Lnet/minecraft/world/phys/HitResult;)V"),
                require = 1, allow = 1)
        private void meldrite$impact(FishingHook projectile, HitResult hit, Operation<Void> original) {
            NativeProjectileEvents.collide(projectile, hit, () -> original.call(projectile, hit));
        }
    }

    @Mixin(LlamaSpit.class)
    public abstract static class Spit {
        @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
                "Lnet/minecraft/world/entity/projectile/LlamaSpit;onHit(Lnet/minecraft/world/phys/HitResult;)V"),
                require = 1, allow = 1)
        private void meldrite$impact(LlamaSpit projectile, HitResult hit, Operation<Void> original) {
            NativeProjectileEvents.collide(projectile, hit, () -> original.call(projectile, hit));
        }
    }

    @Mixin(ShulkerBullet.class)
    public abstract static class Shulker {
        @WrapOperation(method = "tick", at = @At(value = "INVOKE", target =
                "Lnet/minecraft/world/entity/projectile/ShulkerBullet;onHit(Lnet/minecraft/world/phys/HitResult;)V"),
                require = 1, allow = 1)
        private void meldrite$impact(ShulkerBullet projectile, HitResult hit, Operation<Void> original) {
            NativeProjectileEvents.collide(projectile, hit, () -> original.call(projectile, hit));
        }
    }
}
