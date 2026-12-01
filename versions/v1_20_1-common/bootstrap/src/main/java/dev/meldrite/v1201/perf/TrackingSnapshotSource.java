package dev.meldrite.v1201.perf;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

public interface TrackingSnapshotSource {
    Entity meldrite$trackedEntity();
    int meldrite$trackingRange();
    boolean meldrite$hasTrackingListener(ServerPlayer player);

    /** Platform hooks exclude ranges whose evaluation invokes live mod callbacks. */
    default boolean meldrite$canSnapshotTrackingRange() { return true; }
}
