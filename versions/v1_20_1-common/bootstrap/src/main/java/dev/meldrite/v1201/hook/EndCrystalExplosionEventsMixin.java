package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeExplosionEvents;
import dev.meldrite.v1201.compat.NativeIgnitionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.event.block.BlockIgniteEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EndCrystal.class)
public abstract class EndCrystalExplosionEventsMixin {
    @Unique private NativeExplosionEvents.Prime meldrite$prime;

    @WrapMethod(method = "hurt", require = 1)
    private boolean meldrite$hurtScope(DamageSource damage, float amount, Operation<Boolean> original) {
        var previous = meldrite$prime;
        meldrite$prime = null;
        try {
            return original.call(damage, amount);
        } finally {
            meldrite$prime = previous;
        }
    }

    @Inject(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/boss/enderdragon/EndCrystal;remove(Lnet/minecraft/world/entity/Entity$RemovalReason;)V"),
            cancellable = true, require = 1)
    private void meldrite$primeBeforeRemoval(DamageSource damage, float amount,
            CallbackInfoReturnable<Boolean> callback) {
        var crystal = (EndCrystal) (Object) this;
        if (!NativeEntityExtensions.eventsAvailable()) return;
        NativeEntityExtensions.bukkit(crystal);
        if (!damage.is(DamageTypeTags.IS_EXPLOSION)) {
            meldrite$prime = NativeExplosionEvents.prime(crystal, 6.0F, false);
            if (meldrite$prime.cancelled()) callback.setReturnValue(false);
        }
    }

    @WrapOperation(method = "hurt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
            require = 1)
    private Explosion meldrite$parameters(Level world, Entity source, DamageSource damage,
            ExplosionDamageCalculator calculator, double x, double y, double z, float radius, boolean fire,
            Level.ExplosionInteraction interaction, Operation<Explosion> original) {
        var prime = meldrite$prime;
        return original.call(world, source, damage, calculator, x, y, z,
                prime == null ? radius : prime.radius(), prime == null ? fire : prime.fire(), interaction);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 1)
    private boolean meldrite$ignite(Level world, BlockPos pos, BlockState fire, Operation<Boolean> original) {
        return NativeIgnitionEvents.allow(world, pos, BlockIgniteEvent.IgniteCause.ENDER_CRYSTAL,
                (EndCrystal) (Object) this, null) && original.call(world, pos, fire);
    }
}
