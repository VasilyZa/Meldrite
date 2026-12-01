package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePlayerLoginEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps duplicate-login disconnections at the native commit point after plugin admission. */
@Mixin(PlayerList.class)
public abstract class PlayerListLoginEventsMixin {
    @WrapOperation(method = "getPlayerForLogin", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/network/ServerGamePacketListenerImpl;disconnect(Lnet/minecraft/network/chat/Component;)V"))
    private void meldrite$duplicateLogin(ServerGamePacketListenerImpl listener, Component reason,
                                         Operation<Void> original) {
        NativePlayerLoginEvents.disconnectDuplicate(() -> original.call(listener, reason));
    }
}
