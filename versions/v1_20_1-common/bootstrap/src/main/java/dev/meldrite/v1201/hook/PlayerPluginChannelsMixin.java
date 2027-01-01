package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativePluginChannels;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Observe before Fabric Networking's priority-999 handler and Forge's native
// NetworkHooks call. Preserve the loader's packet and buffer ownership.
@Mixin(value = ServerGamePacketListenerImpl.class, priority = 998)
public abstract class PlayerPluginChannelsMixin {
    @Shadow public ServerPlayer player;
    @Inject(method = "handleCustomPayload", at = @At("HEAD"))
    private void meldrite$payload(ServerboundCustomPayloadPacket packet, CallbackInfo ci) {
        NativePluginChannels.receive(player, packet);
    }
}
