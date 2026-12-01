package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.InventoryEventBridge;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.server.network.ServerGamePacketListenerImpl.class)
public abstract class ServerPlayNetworkHandlerInventoryEventsMixin {
    @Inject(method = "handleContainerClick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;clicked(IILnet/minecraft/world/inventory/ClickType;Lnet/minecraft/world/entity/player/Player;)V"), cancellable = true)
    private void meldrite$dispatchInventoryClick(ServerboundContainerClickPacket packet, CallbackInfo callback) {
        net.minecraft.server.network.ServerGamePacketListenerImpl self = (net.minecraft.server.network.ServerGamePacketListenerImpl) (Object) this;
        net.minecraft.world.inventory.AbstractContainerMenu handler = self.player.containerMenu;
        boolean cancelled = InventoryEventBridge.dispatchClickEvent(self.player, handler, packet,
                event -> org.bukkit.Bukkit.getPluginManager().callEvent(event));
        if (cancelled || self.player.containerMenu != handler) {
            // The vanilla method disabled remote tracking immediately before the
            // injected call. Restore it before returning from the cancellable hook.
            handler.resumeRemoteUpdates();
            if (self.player.containerMenu == handler) handler.broadcastFullState();
            callback.cancel();
        }
    }

    @WrapOperation(method = "handleContainerClose", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerPlayer;doCloseContainer()V"))
    private void meldrite$playerClose(net.minecraft.server.level.ServerPlayer player, Operation<Void> original) {
        InventoryEventBridge.pushCloseReason(org.bukkit.event.inventory.InventoryCloseEvent.Reason.PLAYER);
        try {
            original.call(player);
        } finally {
            InventoryEventBridge.popCloseReason();
        }
    }
}
