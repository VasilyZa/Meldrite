package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.PlayerMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ChunkMap.class)
public abstract class PlayerWatchDistanceMixin implements NativePlayerWatchDistanceAccess {
    @Shadow private int viewDistance;
    @Shadow @Final private PlayerMap playerMap;
    @Shadow @Final private Int2ObjectMap<?> entityMap;
    @Shadow public abstract net.minecraft.server.level.DistanceManager getDistanceManager();
    @Shadow protected abstract void updateChunkTracking(ServerPlayer player, ChunkPos pos, MutableObject<ClientboundLevelChunkWithLightPacket> packet, boolean oldWithin, boolean newWithin);
    @Shadow private static boolean isChunkOnRangeBorder(int x, int z, int centerX, int centerZ, int distance) { throw new AssertionError(); }
    @Unique private int meldrite$watchDepth;
    @Unique private int meldrite$worldWatchDistance;
    @WrapMethod(method = "updatePlayerStatus")
    private void meldrite$playerJoinRadius(ServerPlayer player, boolean added, Operation<Void> original) {
        meldrite$withPlayerRadius(player, () -> original.call(player, added));
    }
    @WrapMethod(method = "move")
    private void meldrite$playerWatchRadius(ServerPlayer player, Operation<Void> original) {
        meldrite$withPlayerRadius(player, () -> original.call(player));
    }
    @Unique private void meldrite$withPlayerRadius(ServerPlayer player, Runnable original) {
        // Native player tracking runs on the server thread. Scope the radius across the
        // complete delegated implementation, including helpers introduced by other mixins.
        // Unset players at the outermost call retain the untouched native path.
        if (meldrite$watchDepth == 0 && ((PaperPlayerAccess) player).meldrite$playerState().viewDistance < 0) {
            original.run(); return;
        }
        int previous = viewDistance;
        if (meldrite$watchDepth++ == 0) meldrite$worldWatchDistance = previous;
        viewDistance = NativePlayerDistances.view(player, meldrite$worldWatchDistance);
        try { original.run(); }
        finally { viewDistance = previous; --meldrite$watchDepth; }
    }
    @Override public int meldrite$worldWatchDistance(int current) {
        return meldrite$watchDepth == 0 ? current : meldrite$worldWatchDistance;
    }
    @Inject(method = "getPlayers(Lnet/minecraft/world/level/ChunkPos;Z)Ljava/util/List;", at = @At("RETURN"), cancellable = true)
    private void meldrite$watchers(ChunkPos chunk, boolean edgeOnly, CallbackInfoReturnable<List<ServerPlayer>> ci) {
        var candidates = playerMap.getPlayers(chunk.toLong());
        if (candidates.stream().noneMatch(player -> ((PaperPlayerAccess) player).meldrite$playerState().viewDistance >= 0)) return;
        var result = new ArrayList<ServerPlayer>();
        for (var player : candidates) {
            var center = player.getLastSectionPos(); int radius = NativePlayerDistances.view(player, meldrite$worldWatchDistance(viewDistance));
            boolean within = edgeOnly ? isChunkOnRangeBorder(chunk.x, chunk.z, center.x(), center.z(), radius)
                    : ChunkMap.isChunkInRange(chunk.x, chunk.z, center.x(), center.z(), radius);
            if (within) result.add(player);
        }
        ci.setReturnValue(List.copyOf(result));
    }
    // Loom intermediary, Forge Mojmap and Forge SRG names for the same synthetic callback.
    @Inject(method = "name=/^(?:method_17219|lambda\\$setViewDistance\\$51|m_214860_)$/", at = @At("HEAD"), cancellable = true, remap = false)
    private void meldrite$keepOverrideOnWorldChange(ChunkPos chunk, int previousDistance, MutableObject<ClientboundLevelChunkWithLightPacket> packet, ServerPlayer player, CallbackInfo ci) {
        if (((PaperPlayerAccess) player).meldrite$playerState().viewDistance >= 0) ci.cancel();
    }
    @Override public void meldrite$refreshWatchDistance(ServerPlayer player, int previousDistance) {
        ((NativePlayerDistanceAccess) getDistanceManager()).meldrite$refreshPlayerDistances();
        int distance = NativePlayerDistances.view(player, meldrite$worldWatchDistance(viewDistance));
        var center = player.getLastSectionPos(); int max = Math.max(previousDistance, distance) + 1;
        for (int x = center.x() - max; x <= center.x() + max; x++) {
            for (int z = center.z() - max; z <= center.z() + max; z++) {
                boolean before = ChunkMap.isChunkInRange(x, z, center.x(), center.z(), previousDistance);
                boolean after = ChunkMap.isChunkInRange(x, z, center.x(), center.z(), distance);
                if (before != after) updateChunkTracking(player, new ChunkPos(x, z), new MutableObject<>(), before, after);
            }
        }
        for (var tracker : entityMap.values()) if (tracker instanceof NativeEntityTrackerAccess access) access.meldrite$updateTrackedStatus(player);
    }
}
