package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntityPhysiologyEvents;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Entity.class)
public abstract class EntityAirChangeEventsMixin {
    @WrapOperation(method = "setAirSupply", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/network/syncher/SynchedEntityData;set(Lnet/minecraft/network/syncher/EntityDataAccessor;Ljava/lang/Object;)V"),
            require = 1, allow = 1)
    private void meldrite$air(SynchedEntityData data, EntityDataAccessor<Integer> key, Object value,
                             Operation<Void> original) {
        var entity = (Entity) (Object) this;
        NativeEntityPhysiologyEvents.air(entity, (Integer) value,
                amount -> original.call(data, key, amount), () -> data.set(key, entity.getAirSupply(), true));
    }
}
