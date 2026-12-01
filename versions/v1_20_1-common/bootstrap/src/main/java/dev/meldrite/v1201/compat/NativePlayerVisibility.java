package dev.meldrite.v1201.compat;

import dev.meldrite.v1201.hook.PlayerEntityTrackersAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

/** Applies visibility to initial tracking, re-tracking, and immediate hide/show. */
public final class NativePlayerVisibility {
    private NativePlayerVisibility() {}
    public static boolean canSee(ServerPlayer viewer, Entity entity) {
        return viewer.getUUID().equals(entity.getUUID()) || ((PaperPlayerAccess) viewer).meldrite$playerState()
                .canSee(entity.getUUID(), ((PaperEntityAccess) entity).meldrite$isVisibleByDefault());
    }
    public static void update(ServerPlayer viewer, Entity entity, boolean visible) {
        if (viewer == entity || viewer.connection == null) return;
        if (entity instanceof ServerPlayer player) {
            viewer.connection.send(visible
                    ? net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(java.util.List.of(player))
                    : new net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket(java.util.List.of(player.getUUID())));
        }
        if (!(entity.level() instanceof ServerLevel world) || viewer.serverLevel() != world) return;
        var storage = world.getChunkSource().chunkMap;
        var tracker = ((PlayerEntityTrackersAccess) storage).meldrite$entityTrackers().get(entity.getId());
        if (tracker instanceof NativeEntityTrackerAccess access) {
            if (visible) access.meldrite$updateTrackedStatus(viewer); else access.meldrite$stopTracking(viewer);
        }
    }
}
