package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeResurrectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityResurrectionStatisticsMixin {
    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerPlayer;awardStat(Lnet/minecraft/stats/Stat;)V"), require = 1)
    private void meldrite$resurrectionStatistic(ServerPlayer player, Stat<?> statistic,
            Operation<Void> original, @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeResurrectionEvents.statistic(player, () -> original.call(player, statistic))) {
            callback.setReturnValue(false);
        }
    }
}
