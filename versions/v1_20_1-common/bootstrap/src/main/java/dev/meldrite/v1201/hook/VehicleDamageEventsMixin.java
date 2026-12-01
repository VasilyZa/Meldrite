package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeDamageEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({net.minecraft.world.entity.vehicle.Boat.class, net.minecraft.world.entity.vehicle.AbstractMinecart.class})
public abstract class VehicleDamageEventsMixin {
    @WrapMethod(method = "hurt")
    private boolean meldrite$damage(DamageSource source, float amount, Operation<Boolean> original) {
        Entity entity = (Entity) (Object) this;
        if (!NativeDamageEvents.available(entity) || entity.isInvulnerableTo(source)) return original.call(source, amount);
        var event = NativeDamageEvents.vehicleDamage(entity, source, amount);
        if (event.isCancelled() || entity.isRemoved()) return false;
        float edited = (float) event.getDamage();
        float wobble = entity instanceof net.minecraft.world.entity.vehicle.Boat boat ? boat.getDamage() : ((net.minecraft.world.entity.vehicle.AbstractMinecart) entity).getDamage();
        if (source.isCreativePlayer() || wobble + edited * 10 > 40) {
            if (!NativeDamageEvents.vehicleDestroy(entity, source)) {
                if (entity instanceof net.minecraft.world.entity.vehicle.Boat boat) { boat.setHurtDir(-boat.getHurtDir()); boat.setHurtTime(10); boat.setDamage(40); }
                else { var cart = (net.minecraft.world.entity.vehicle.AbstractMinecart) entity; cart.setHurtDir(-cart.getHurtDir()); cart.setHurtTime(10); cart.setDamage(40); }
                ((EntityPaperFlagAccessMixin) entity).meldrite$scheduleVelocityUpdate(); entity.gameEvent(net.minecraft.world.level.gameevent.GameEvent.ENTITY_DAMAGE, source.getEntity()); return true;
            }
        }
        return !entity.isRemoved() && original.call(source, edited);
    }
}
