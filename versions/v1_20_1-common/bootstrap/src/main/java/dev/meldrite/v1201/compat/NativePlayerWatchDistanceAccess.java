package dev.meldrite.v1201.compat;

import net.minecraft.server.level.ServerPlayer;

public interface NativePlayerWatchDistanceAccess {
    void meldrite$refreshWatchDistance(ServerPlayer player, int previousDistance);
    default int meldrite$worldWatchDistance(int current) { return current; }
}
