package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ExplosionEventAccess;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserves the Forge start-event decision for the Bukkit createExplosion result. */
@Mixin(Level.class)
public abstract class ExplosionStartEventsMixin {
    @WrapOperation(method = "explode(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/level/ExplosionDamageCalculator;DDDFZLnet/minecraft/world/level/Level$ExplosionInteraction;Z)Lnet/minecraft/world/level/Explosion;",
            at = @At(value = "INVOKE", target = "Lnet/minecraftforge/event/ForgeEventFactory;onExplosionStart(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/Explosion;)Z", remap = false),
            require = 1)
    private boolean meldrite$start(Level level, Explosion explosion, Operation<Boolean> original) {
        boolean cancelled = original.call(level, explosion);
        if (cancelled) ((ExplosionEventAccess) explosion).meldrite$markCancelled();
        return cancelled;
    }
}
