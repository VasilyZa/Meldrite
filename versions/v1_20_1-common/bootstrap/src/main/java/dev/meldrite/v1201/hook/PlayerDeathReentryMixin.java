package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativePlayerDeathEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({LivingEntity.class, Player.class, ServerPlayer.class})
public abstract class PlayerDeathReentryMixin {
    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$rejectDeathCallbackDamage(DamageSource source, float amount,
                                                   CallbackInfoReturnable<Boolean> callback) {
        if (NativePlayerDeathEvents.active((LivingEntity) (Object) this)) callback.setReturnValue(false);
    }
}
