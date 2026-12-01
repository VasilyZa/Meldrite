package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntityPhysiologyEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class PlayerCombustEventsMixin {
    @WrapOperation(method = "attack", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;setSecondsOnFire(I)V"), require = 2, allow = 2)
    private void meldrite$combust(Entity entity, int seconds, Operation<Void> original) {
        NativeEntityPhysiologyEvents.combustByEntity(entity, (Player) (Object) this, seconds,
                amount -> original.call(entity, amount));
    }
}
