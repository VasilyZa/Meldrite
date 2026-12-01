package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeExplosionEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Creeper.class)
public abstract class CreeperExplosionEventsMixin {
    @Shadow private int swell;
    @Shadow private int explosionRadius;
    @Unique private NativeExplosionEvents.Prime meldrite$prime;

    @WrapMethod(method = "explodeCreeper", require = 1)
    private void meldrite$primeBeforeDeath(Operation<Void> original) {
        var creeper = (Creeper) (Object) this;
        if (creeper.level().isClientSide) {
            original.call();
            return;
        }
        int fuse = swell;
        var prime = NativeExplosionEvents.prime(creeper, explosionRadius * (creeper.isPowered() ? 2.0F : 1.0F), false);
        if (prime.cancelled()) {
            if (!creeper.isRemoved() && swell == fuse) swell = 0;
            return;
        }
        if (swell != fuse) return;
        var previous = meldrite$prime;
        meldrite$prime = prime;
        try {
            original.call();
        } finally {
            meldrite$prime = previous;
        }
    }

    @WrapOperation(method = "explodeCreeper", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
            require = 1)
    private Explosion meldrite$parameters(Level level, Entity source, double x, double y, double z, float radius,
            Level.ExplosionInteraction interaction, Operation<Explosion> original) {
        var prime = meldrite$prime;
        if (prime == null) return original.call(level, source, x, y, z, radius, interaction);
        return level.explode(source, x, y, z, prime.radius(), prime.fire(), interaction);
    }
}
