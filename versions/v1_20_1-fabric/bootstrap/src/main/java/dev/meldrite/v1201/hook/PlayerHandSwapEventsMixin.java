package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativePlayerHandSwap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerHandSwapEventsMixin {
    @WrapOperation(method = "handlePlayerAction", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;setItemInHand(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)V"), require = 2)
    private void meldrite$swapHands(ServerPlayer player, InteractionHand hand, ItemStack item, Operation<Void> original,
            @Share("meldrite$handSwap") LocalRef<NativePlayerHandSwap.Result> swap, @Cancellable CallbackInfo callback) {
        var result = swap.get();
        if (result == null) {
            result = NativePlayerHandSwap.dispatch(player, player.getOffhandItem(), player.getMainHandItem());
            swap.set(result);
        }
        if (result.cancelled()) {
            callback.cancel();
            return;
        }
        original.call(player, hand, hand == InteractionHand.MAIN_HAND ? result.mainHand() : result.offHand());
    }
}
