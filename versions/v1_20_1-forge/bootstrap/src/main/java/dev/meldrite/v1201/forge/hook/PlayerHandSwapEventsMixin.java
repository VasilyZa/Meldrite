package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePlayerHandSwap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingSwapItemsEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerHandSwapEventsMixin {
    @WrapOperation(method = "handlePlayerAction", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/common/ForgeHooks;onLivingSwapHandItems(Lnet/minecraft/world/entity/LivingEntity;)Lnet/minecraftforge/event/entity/living/LivingSwapItemsEvent$Hands;"),
            require = 1)
    private LivingSwapItemsEvent.Hands meldrite$swapHands(LivingEntity entity, Operation<LivingSwapItemsEvent.Hands> original) {
        var event = original.call(entity);
        if (event.isCanceled()) return event;
        var result = NativePlayerHandSwap.dispatch((ServerPlayer) entity,
                event.getItemSwappedToMainHand(), event.getItemSwappedToOffHand());
        if (result.cancelled()) event.setCanceled(true);
        else {
            event.setItemSwappedToMainHand(result.mainHand());
            event.setItemSwappedToOffHand(result.offHand());
        }
        return event;
    }
}
