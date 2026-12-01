package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeVehicleEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({Boat.class, AbstractMinecart.class})
public abstract class VehicleMovementEventsMixin {
    @WrapMethod(method = "tick")
    private void meldrite$vehicleTick(Operation<Void> original) {
        NativeVehicleEvents.tick((Entity) (Object) this, original);
    }
}
