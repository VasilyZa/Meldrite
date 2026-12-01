package dev.meldrite.v1201.hook;

import net.minecraft.network.Connection;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Stable connection and latency names used by 1.20-era NMS integrations. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class LegacyNetworkHandlerAliasesMixin implements dev.meldrite.v1201.compat.NativePlayerConnectionAccess {
    @Shadow private Connection connection;
    @Shadow public net.minecraft.server.level.ServerPlayer player;

    @Override public Connection meldrite$connection() {
        return connection;
    }

    public Connection connection() {
        return connection;
    }

    public int latency() {
        return player == null ? 0 : player.latency;
    }

    /** Modern name used by packet-only teleport integrations; delegates to the native request path. */
    public void internalTeleport(double x, double y, double z, float yaw, float pitch) {
        ((ServerGamePacketListenerImpl) (Object) this).teleport(x, y, z, yaw, pitch);
    }
}
