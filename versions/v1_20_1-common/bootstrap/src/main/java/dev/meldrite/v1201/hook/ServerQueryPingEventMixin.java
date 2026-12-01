package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeServerListPingBridge;
import java.net.InetSocketAddress;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.status.ClientboundStatusResponsePacket;
import net.minecraft.network.protocol.status.ServerStatus;
import net.minecraft.network.protocol.status.ServerboundStatusRequestPacket;
import net.minecraft.server.network.ServerStatusPacketListenerImpl;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps vanilla request state and duplicate-request handling; only replaces the response metadata. */
@Mixin(ServerStatusPacketListenerImpl.class)
public abstract class ServerQueryPingEventMixin implements NativeServerListPingBridge.HandshakeClient {
    @Shadow @Final private Connection connection;
    @Shadow @Final private ServerStatus status;
    @Unique private ServerStatus meldrite$response;
    @Unique private int meldrite$clientProtocol = -1;
    @Unique private InetSocketAddress meldrite$virtualHost;

    @Override public void meldrite$setHandshake(int protocolVersion, String hostname, int port) {
        meldrite$clientProtocol = protocolVersion;
        meldrite$virtualHost = InetSocketAddress.createUnresolved(hostname, port);
    }

    @Override public InetSocketAddress getAddress() {
        if (connection.getRemoteAddress() instanceof InetSocketAddress socket) return socket;
        throw new IllegalStateException("Query connection address is not an InetSocketAddress: " + connection.getRemoteAddress());
    }

    @Override public int getProtocolVersion() { return meldrite$clientProtocol; }
    @Override public InetSocketAddress getVirtualHost() { return meldrite$virtualHost; }

    // Vanilla sets responseSent before constructing a response. Cancelling here keeps
    // its duplicate-request guard while preventing even an empty status packet.
    @Inject(method = "handleStatusRequest", at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/network/ServerStatusPacketListenerImpl;hasRequestedStatus:Z",
            opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER), cancellable = true)
    private void meldrite$dispatchPing(ServerboundStatusRequestPacket packet, CallbackInfo callback) {
        meldrite$response = NativeServerListPingBridge.response(status, this);
        if (meldrite$response == null) {
            connection.disconnect(Component.empty());
            callback.cancel();
        }
    }

    @ModifyArg(method = "handleStatusRequest", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/network/Connection;send(Lnet/minecraft/network/protocol/Packet;)V"), index = 0)
    private Packet<?> meldrite$pingMetadata(Packet<?> packet) {
        ServerStatus response = java.util.Objects.requireNonNull(meldrite$response, "Status response was not prepared");
        // Forge caches serialized status. Rebuild the packet when plugin edits
        // produce new metadata so the response retains Forge data and fresh JSON.
        return response == status ? packet : new ClientboundStatusResponsePacket(response);
    }
}
