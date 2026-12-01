package dev.meldrite.v1201.hook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDamageEvents;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(net.minecraft.world.food.FoodData.class)
public abstract class HungerHealingReasonMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V", ordinal = 0), require = 1)
    private void meldrite$fastReason(Player entity, float amount, Operation<Void> original) { NativeDamageEvents.withHealReason(org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.SATIATED, true, () -> original.call(entity, amount)); }
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;heal(F)V", ordinal = 1), require = 1)
    private void meldrite$reason(Player entity, float amount, Operation<Void> original) { NativeDamageEvents.withHealReason(org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason.SATIATED, () -> original.call(entity, amount)); }
}
