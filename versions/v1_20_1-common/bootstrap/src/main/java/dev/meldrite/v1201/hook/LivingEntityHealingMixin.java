package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeDamageEvents;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason;
import org.spongepowered.asm.mixin.Mixin;

/** Dispatches Bukkit healing while keeping the native platform's heal operation. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityHealingMixin {
    @WrapMethod(method = "heal(F)V")
    private void meldrite$heal(float amount, Operation<Void> original) {
        NativeDamageEvents.heal((LivingEntity) (Object) this, amount,
                NativeDamageEvents.healReason(), NativeDamageEvents.fastHeal(), original);
    }

    public void heal(float amount, RegainReason reason) {
        heal(amount, reason, false);
    }

    public void heal(float amount, RegainReason reason, boolean fast) {
        NativeDamageEvents.withHealReason(reason, fast, () -> ((LivingEntity) (Object) this).heal(amount));
    }
}
