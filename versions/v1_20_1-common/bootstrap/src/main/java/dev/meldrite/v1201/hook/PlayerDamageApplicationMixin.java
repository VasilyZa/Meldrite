package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeDamageEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Player.class)
public abstract class PlayerDamageApplicationMixin {
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterArmorAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float meldrite$armor(Player entity, DamageSource source, float amount, Operation<Float> original) { var state = NativeDamageEvents.active(entity, source); return state == null ? original.call(entity, source, amount) : NativeDamageEvents.armorStage(state); }
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getDamageAfterMagicAbsorb(Lnet/minecraft/world/damagesource/DamageSource;F)F"))
    private float meldrite$magic(Player entity, DamageSource source, float amount, Operation<Float> original) { var state = NativeDamageEvents.active(entity, source); return state == null ? original.call(entity, source, amount) : NativeDamageEvents.magicStage(state); }
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;getAbsorptionAmount()F", ordinal = 0))
    private float meldrite$absorption(Player entity, Operation<Float> original) { var state = NativeDamageEvents.activeFor(entity); return state == null ? original.call(entity) : NativeDamageEvents.absorption(state); }
    @WrapOperation(method = "actuallyHurt", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Player;setAbsorptionAmount(F)V"))
    private void meldrite$consumeAbsorption(Player entity, float amount, Operation<Void> original) { var state = NativeDamageEvents.activeFor(entity); original.call(entity, state == null ? amount : Math.max(0, entity.getAbsorptionAmount() - NativeDamageEvents.absorption(state))); }
}
