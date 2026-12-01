package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeExplosionEvents;
import dev.meldrite.v1201.compat.TntNativeAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(PrimedTnt.class)
public abstract class PrimedTntExplosionEventsMixin {
    @Inject(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/item/PrimedTnt;discard()V"), require = 1)
    private void meldrite$retainIdentity(CallbackInfo callback) {
        var entity = (PrimedTnt) (Object) this;
        if (!entity.level().isClientSide && !entity.isRemoved() && NativeEntityExtensions.eventsAvailable()) {
            NativeEntityExtensions.bukkit(entity);
        }
    }

    @WrapOperation(method = "explode", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;explode(Lnet/minecraft/world/entity/Entity;DDDFLnet/minecraft/world/level/Level$ExplosionInteraction;)Lnet/minecraft/world/level/Explosion;"),
            require = 1)
    private Explosion meldrite$prime(Level level, Entity source, double x, double y, double z, float radius,
            Level.ExplosionInteraction interaction, Operation<Explosion> original) {
        var state = (TntNativeAccess) this;
        var prime = NativeExplosionEvents.prime(source, state.meldrite$resolveYield(radius),
                state.meldrite$resolveIncendiary(false));
        if (prime.cancelled()) return null;
        return level.explode(source, x, y, z, prime.radius(), prime.fire(), interaction);
    }
}
