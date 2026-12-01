package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.perf.TrackingBatch;
import dev.meldrite.v1201.perf.TrackingSnapshotSource;
import java.util.Set;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerPlayerConnection;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.server.level.ChunkMap$TrackedEntity", priority = 900)
public abstract class EntityTrackerPerformanceMixin implements TrackingSnapshotSource {
    @Shadow @Final private Entity entity;
    @Shadow @Final private Set<ServerPlayerConnection> seenBy;
    @Invoker("getEffectiveRange") protected abstract int meldrite$maxTrackDistance();
    @Override public Entity meldrite$trackedEntity() { return entity; }
    @Override public int meldrite$trackingRange() { return meldrite$maxTrackDistance(); }
    @Override public boolean meldrite$hasTrackingListener(ServerPlayer player) { return seenBy.contains(player.connection); }
    @Inject(method = "updatePlayer(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("HEAD"), cancellable = true)
    private void meldrite$outsideTracking(ServerPlayer player, CallbackInfo ci) {
        if (TrackingBatch.outside(this, player)) ci.cancel();
    }
}
