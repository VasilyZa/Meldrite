package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityPhysiologyEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class EntityCombustEventsMixin {
    @WrapMethod(method = "setSecondsOnFire")
    private void meldrite$combust(int seconds, Operation<Void> original) {
        NativeEntityPhysiologyEvents.combust((Entity) (Object) this, seconds, amount -> original.call(amount));
    }

    @WrapOperation(method = "lavaHurt", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;setSecondsOnFire(I)V"), require = 1, allow = 1)
    private void meldrite$lava(Entity entity, int seconds, Operation<Void> original) {
        NativeEntityPhysiologyEvents.combustByBlock(entity, null, seconds,
                amount -> original.call(entity, amount));
    }

    @WrapOperation(method = "thunderHit", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;setSecondsOnFire(I)V"), require = 1, allow = 1)
    private void meldrite$lightning(Entity entity, int seconds, Operation<Void> original,
                                    @Local(argsOnly = true) LightningBolt source) {
        NativeEntityPhysiologyEvents.combustByEntity(entity, source, seconds,
                amount -> original.call(entity, amount));
    }
}
