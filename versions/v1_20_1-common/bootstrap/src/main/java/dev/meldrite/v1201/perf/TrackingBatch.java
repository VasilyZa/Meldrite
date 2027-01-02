package dev.meldrite.v1201.perf;

import dev.meldrite.v1201.compat.NativePlayerDistances;
import dev.meldrite.v1201.hook.PlayerEntityTrackersAccess;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** A tick-scoped broad phase; native tracking and packets remain on the server thread. */
public final class TrackingBatch {
    private static final long MAX_SNAPSHOT_PAIRS = 4_194_304L;
    private static final ThreadLocal<Tick> CURRENT = new ThreadLocal<>();
    private static final class Tick {
        boolean attempted;
        TrackingBatch batch;
    }
    private record Tracked(Entity entity, Vec3 position, Object world, int range, int row) { }
    private final ChunkMap storage;
    private final Map<Object, Tracked> tracked;
    private final Map<ServerPlayer, Integer> players;
    private final Vec3[] playerPositions;
    private final Object[] playerWorlds;
    private final int[] views;
    private final DistanceBatch.Nearby nearby;

    private TrackingBatch(ChunkMap storage, List<ServerPlayer> viewers,
                          TrackingSnapshotSource[] sources) {
        this.storage = storage;
        tracked = new IdentityHashMap<>(sources.length);
        players = new IdentityHashMap<>(viewers.size());
        playerPositions = new Vec3[viewers.size()];
        playerWorlds = new Object[viewers.size()];
        views = new int[viewers.size()];
        double[] playerX = new double[viewers.size()], playerZ = new double[viewers.size()];
        int worldView = NativePlayerDistances.worldView(storage);
        for (int i = 0; i < viewers.size(); i++) {
            ServerPlayer player = viewers.get(i);
            players.put(player, i);
            Vec3 position = playerPositions[i] = player.position();
            playerWorlds[i] = player.level();
            playerX[i] = position.x; playerZ[i] = position.z;
            views[i] = NativePlayerDistances.view(player, worldView);
        }
        double[] x = new double[sources.length], z = new double[sources.length];
        int[] ranges = new int[sources.length];
        Entity[] entities = new Entity[sources.length];
        Vec3[] positions = new Vec3[sources.length];
        Object[] worlds = new Object[sources.length];
        for (int i = 0; i < sources.length; i++) {
            TrackingSnapshotSource source = sources[i];
            Entity entity = source.meldrite$trackedEntity();
            Vec3 position = positions[i] = entity.position();
            worlds[i] = entity.level();
            if (!source.meldrite$canSnapshotTrackingRange()) continue;
            x[i] = position.x;
            z[i] = position.z;
            ranges[i] = source.meldrite$trackingRange();
            if (source.meldrite$canSnapshotTrackingRange()) entities[i] = entity;
        }
        nearby = DistanceBatch.tracking(x, z, ranges, playerX, playerZ, views);
        for (int i = 0; i < sources.length; i++) {
            if (entities[i] != null)
                tracked.put(sources[i], new Tracked(entities[i], positions[i], worlds[i], ranges[i], i));
        }
    }

    public static void run(Runnable operation) {
        if (!PerformanceSettings.TRACKING) {
            operation.run();
            return;
        }
        Tick previous = CURRENT.get();
        // A nested native fallback must never consume its caller's batch.
        CURRENT.set(new Tick());
        try {
            operation.run();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    /** The second pass supplies the same roster to every tracker. Even a failed preparation runs once. */
    public static void prepare(ChunkMap storage, List<ServerPlayer> moved) {
        Tick tick = CURRENT.get();
        if (tick == null || tick.attempted) return;
        tick.attempted = true;
        tick.batch = snapshot(storage, moved);
    }

    private static TrackingBatch snapshot(ChunkMap storage, List<ServerPlayer> viewers) {
        if (viewers.size() < 16
                || !(storage instanceof PlayerEntityTrackersAccess access)
                || !access.meldrite$trackingLevel().getServer().isSameThread()
                || viewers == access.meldrite$trackingLevel().players()) return null;
        var sources = access.meldrite$entityTrackers();
        // Snapshot/dispatch overhead dominates small rosters; retain their original path.
        long pairs = (long) sources.size() * viewers.size();
        if (pairs < 16384 || pairs > MAX_SNAPSHOT_PAIRS) return null;
        var eligible = new ArrayList<TrackingSnapshotSource>(sources.size());
        for (Object entry : sources.values().toArray()) {
            if (!(entry instanceof TrackingSnapshotSource source)) return null;
            if (source.meldrite$canSnapshotTrackingRange()) eligible.add(source);
        }
        if ((long) eligible.size() * viewers.size() < 16384) return null;
        return new TrackingBatch(storage, viewers, eligible.toArray(TrackingSnapshotSource[]::new));
    }

    /** Only the already untracked, provably out-of-range no-op can be skipped. */
    public static boolean outside(Object tracker, ServerPlayer player) {
        Tick tick = CURRENT.get();
        if (tick == null || tick.batch == null) return false;
        TrackingBatch batch = tick.batch;
        Tracked target = batch.tracked.get(tracker);
        Integer index = batch.players.get(player);
        if (target == null || index == null || batch.nearby.get(target.row, index)) return false;
        TrackingSnapshotSource source = (TrackingSnapshotSource) tracker;
        if (source.meldrite$hasTrackingListener(player) || !source.meldrite$canSnapshotTrackingRange()) return false;
        Entity entity = source.meldrite$trackedEntity();
        if (!batch.matches(target, entity, player, index) || source.meldrite$trackingRange() != target.range) return false;
        // A callback can teleport, change passengers/range, or change a player's view in this tick.
        // Such changes invalidate the snapshot immediately and use the native method.
        return source.meldrite$canSnapshotTrackingRange()
                && batch.matches(target, entity, player, index)
                && !source.meldrite$hasTrackingListener(player);
    }

    private boolean matches(Tracked target, Entity entity, ServerPlayer player, int index) {
        return entity == target.entity && entity != player && entity.position() == target.position
                && entity.level() == target.world && player.position() == playerPositions[index]
                && player.level() == playerWorlds[index]
                && NativePlayerDistances.view(player, NativePlayerDistances.worldView(storage)) == views[index];
    }
}
