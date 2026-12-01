package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeServerListPingBridge;
import dev.meldrite.v1201.compat.NativePlayerLoginEvents;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import net.minecraft.server.network.ServerHandshakePacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Passes the native handshake fields to their connection's status or login listener. */
@Mixin(ServerHandshakePacketListenerImpl.class)
public abstract class ServerHandshakeStatusClientMixin {
    @Shadow @Final private Connection connection;

    @Inject(method = "handleIntention", at = @At("RETURN"))
    private void meldrite$statusClient(ClientIntentionPacket packet, CallbackInfo callback) {
        if (packet.getIntention() == ConnectionProtocol.STATUS
                && connection.getPacketListener() instanceof NativeServerListPingBridge.HandshakeClient client) {
            client.meldrite$setHandshake(packet.getProtocolVersion(), packet.getHostName(), packet.getPort());
        }
        if (packet.getIntention() == ConnectionProtocol.LOGIN
                && connection.getPacketListener() instanceof NativePlayerLoginEvents.HandshakeClient client) {
            client.meldrite$setLoginHostname(packet.getHostName() + ":" + packet.getPort());
        }
    }
}
