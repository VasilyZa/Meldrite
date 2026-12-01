package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeResurrectionEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
public abstract class LivingEntityResurrectionEventsMixin {
    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraftforge/common/ForgeHooks;onLivingUseTotem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/InteractionHand;)Z",
            remap = false), require = 1)
    private boolean meldrite$nativeTotemDecision(LivingEntity entity, DamageSource source, ItemStack stack,
            InteractionHand hand, Operation<Boolean> original,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        boolean allowed = NativeResurrectionEvents.nativeDecision(entity,
                () -> original.call(entity, source, stack, hand));
        if (NativeResurrectionEvents.invalid(entity)) callback.setReturnValue(false);
        return allowed;
    }

    @WrapOperation(method = "checkTotemDeathProtection", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/level/ServerPlayer;awardStat(Lnet/minecraft/stats/Stat;I)V"), require = 1)
    private void meldrite$resurrectionStatistic(ServerPlayer player, Stat<?> statistic, int amount,
            Operation<Void> original, @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (!NativeResurrectionEvents.statistic(player, () -> original.call(player, statistic, amount))) {
            callback.setReturnValue(false);
        }
    }
}
