package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntityToggleEvents;
import net.minecraft.world.entity.monster.Strider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Strider.class)
public abstract class StriderTemperatureEventsMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/monster/Strider;setSuffocating(Z)V"), require = 1)
    private void meldrite$temperature(Strider strider, boolean shivering, Operation<Void> original) {
        if (NativeEntityToggleEvents.striderTemperature(strider, shivering)) original.call(strider, shivering);
    }
}
