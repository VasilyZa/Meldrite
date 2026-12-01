package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.objects.ObjectSet;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.DistanceManager;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.server.level.TickingTracker;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.*;

/** Per-player coverage uses the existing native loading and simulation propagators. */
@Mixin(DistanceManager.class)
public abstract class PlayerDistanceTicketMixin implements NativePlayerDistanceAccess {
    @Shadow @Final private Long2ObjectMap<ObjectSet<ServerPlayer>> playersPerChunk;
    @Shadow @Final private TickingTracker tickingTicketsTracker;
    @Shadow private int simulationDistance;
    @Unique private NativeNearbyPlayerSource meldrite$nearby;
    @Unique private int meldrite$worldViewDistance;
    @Unique private boolean meldrite$weightedView;
    @Unique private boolean meldrite$weightedSimulation;
    @Unique private LongOpenHashSet meldrite$viewCenters = new LongOpenHashSet();
    @Unique private Long2IntOpenHashMap meldrite$simulationLevels = new Long2IntOpenHashMap();
    @Override public void meldrite$bindNearbySource(NativeNearbyPlayerSource source) { meldrite$nearby = source; }
    @Override public boolean meldrite$weightedViewSources() { return meldrite$weightedView; }
    @Override public int meldrite$viewSourceLevel(long chunk) {
        var players = playersPerChunk.get(chunk);
        if (players == null || players.isEmpty()) return Integer.MAX_VALUE;
        int radius = 0;
        for (var player : players) radius = Math.max(radius, NativePlayerDistances.view(player, meldrite$worldViewDistance));
        return 32 - radius;
    }
    @WrapMethod(method = "updatePlayerTickets")
    private void meldrite$worldView(int radius, Operation<Void> original) {
        // The merged implementation owns its loading sources; preserve all of its work.
        original.call(radius);
        meldrite$worldViewDistance = radius;
        if (meldrite$weightedView) {
            meldrite$nearby.meldrite$setRadius(32);
            meldrite$refreshPlayerDistances();
        }
    }
    @WrapMethod(method = "addPlayer")
    private void meldrite$enterSource(SectionPos section, ServerPlayer player, Operation<Void> original) {
        original.call(section, player);
        meldrite$moveSource(player);
    }
    @WrapMethod(method = "removePlayer")
    private void meldrite$leaveSource(SectionPos section, ServerPlayer player, Operation<Void> original) {
        original.call(section, player);
        meldrite$moveSource(player);
    }
    @Unique private void meldrite$moveSource(ServerPlayer player) {
        var state = ((PaperPlayerAccess) player).meldrite$playerState();
        if (meldrite$weightedView || meldrite$weightedSimulation || state.viewDistance >= 0 || state.simulationDistance >= 0) meldrite$refreshPlayerDistances();
    }
    @WrapMethod(method = "updateSimulationDistance")
    private void meldrite$worldSimulation(int distance, Operation<Void> original) {
        int previous = simulationDistance;
        original.call(distance);
        if (meldrite$weightedSimulation && previous != simulationDistance) {
            // Vanilla relevels all PLAYER tickets. Their current level is now the new world default.
            meldrite$simulationLevels.clear();
            for (long chunk : playersPerChunk.keySet()) meldrite$simulationLevels.put(chunk, meldrite$simulationLevel(simulationDistance));
            meldrite$refreshPlayerDistances();
        }
    }
    @Override public void meldrite$refreshPlayerDistances() {
        boolean view = false, simulation = false;
        for (var players : playersPerChunk.values()) for (var player : players) {
            var state = ((PaperPlayerAccess) player).meldrite$playerState();
            view |= state.viewDistance >= 0; simulation |= state.simulationDistance >= 0;
        }
        if (view || meldrite$weightedView) {
            boolean changed = view != meldrite$weightedView;
            meldrite$weightedView = view;
            if (changed) meldrite$nearby.meldrite$setRadius(view ? 32 : meldrite$worldViewDistance);
            var centers = new LongOpenHashSet(meldrite$viewCenters);
            centers.addAll(playersPerChunk.keySet());
            for (long chunk : centers) {
                var players = playersPerChunk.get(chunk);
                int level = players == null || players.isEmpty() ? Integer.MAX_VALUE : view ? meldrite$viewSourceLevel(chunk) : 0;
                meldrite$nearby.meldrite$source(chunk, level);
            }
            meldrite$viewCenters.clear();
            if (view) meldrite$viewCenters.addAll(playersPerChunk.keySet());
        }
        if (simulation || meldrite$weightedSimulation) {
            var centers = new LongOpenHashSet(meldrite$simulationLevels.keySet());
            centers.addAll(playersPerChunk.keySet());
            int defaultLevel = meldrite$simulationLevel(simulationDistance);
            for (long chunk : centers) {
                var position = new ChunkPos(chunk);
                // Enter/leave still perform their native default-ticket operation before this hook.
                tickingTicketsTracker.removeTicket(TicketType.PLAYER, position, defaultLevel, position);
                if (meldrite$simulationLevels.containsKey(chunk)) tickingTicketsTracker.removeTicket(TicketType.PLAYER, position, meldrite$simulationLevels.get(chunk), position);
                var players = playersPerChunk.get(chunk);
                if (players == null || players.isEmpty()) { meldrite$simulationLevels.remove(chunk); continue; }
                int radius = 0;
                for (var player : players) radius = Math.max(radius, NativePlayerDistances.simulation(player, simulationDistance));
                int level = meldrite$simulationLevel(radius);
                tickingTicketsTracker.addTicket(TicketType.PLAYER, position, level, position);
                if (simulation) meldrite$simulationLevels.put(chunk, level); else meldrite$simulationLevels.remove(chunk);
            }
            meldrite$weightedSimulation = simulation;
        }
    }
    @Unique private static int meldrite$simulationLevel(int distance) { return Math.max(0, ChunkLevel.byStatus(FullChunkStatus.ENTITY_TICKING) - distance); }
    @Override public void meldrite$flushDistanceSources() { meldrite$nearby.meldrite$flushSources(); tickingTicketsTracker.runAllUpdates(); }
    @Override public int meldrite$loadingLevel(long chunk) { return meldrite$nearby.meldrite$sourceLevel(chunk); }
}
