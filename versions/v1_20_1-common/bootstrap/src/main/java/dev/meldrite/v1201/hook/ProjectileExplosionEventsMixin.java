package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ExplosiveProjectileNativeAccess;
import dev.meldrite.v1201.compat.NativeExplosionEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.LargeFireball;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({LargeFireball.class, WitherSkull.class})
public abstract class ProjectileExplosionEventsMixin {
    @WrapOperation(method = "onHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
            require = 1)
    private Explosion meldrite$prime(Level world, Entity source, double x, double y, double z, float radius,
            boolean fire, Level.ExplosionInteraction interaction, Operation<Explosion> original) {
        var state = (ExplosiveProjectileNativeAccess) this;
        var prime = NativeExplosionEvents.prime(source, state.meldrite$resolveYield(radius),
                state.meldrite$resolveIncendiary(fire));
        if (prime.cancelled()) return null;
        return original.call(world, source, x, y, z, prime.radius(), prime.fire(), interaction);
    }
}
