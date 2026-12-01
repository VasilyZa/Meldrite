package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecartContainer;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({AbstractMinecartContainer.class, ChestBoat.class})
public abstract class ContainerVehicleLimitedRegionEntitiesMixin {
    @WrapOperation(method = "remove", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/Containers;dropContents(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/Container;)V"),
            require = 1, allow = 1)
    private void meldrite$isolateGenerationInventoryDrop(Level level, Entity entity, Container contents,
            Operation<Void> original) {
        if (NativeLimitedRegionEntities.owner(entity) != null) {
            NativeLimitedRegionEntities.guardRemoval(entity);
        } else {
            original.call(level, entity, contents);
        }
    }
}
