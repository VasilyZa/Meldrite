package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeEntityPhysiologyEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.SmallFireball;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({AbstractArrow.class, SmallFireball.class})
public abstract class ProjectileCombustEventsMixin {
    @WrapOperation(method = "onHitEntity", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/Entity;setSecondsOnFire(I)V"), require = 1, allow = 1)
    private void meldrite$combust(Entity entity, int seconds, Operation<Void> original) {
        NativeEntityPhysiologyEvents.combustByEntity(entity, (Projectile) (Object) this, seconds,
                amount -> original.call(entity, amount));
    }
}
