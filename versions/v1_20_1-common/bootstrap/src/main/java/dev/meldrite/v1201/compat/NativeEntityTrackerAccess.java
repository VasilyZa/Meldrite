package dev.meldrite.v1201.compat;
import net.minecraft.server.level.ServerPlayer;
public interface NativeEntityTrackerAccess {
    void meldrite$stopTracking(ServerPlayer viewer);
    void meldrite$updateTrackedStatus(ServerPlayer viewer);
    java.util.Set<net.minecraft.server.network.ServerPlayerConnection> meldrite$trackingConnections();
}
