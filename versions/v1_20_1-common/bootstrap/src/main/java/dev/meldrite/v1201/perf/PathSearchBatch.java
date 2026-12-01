package dev.meldrite.v1201.perf;

import dev.meldrite.scheduler.ComputeService;
import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Target;

/** Exact multi-target heuristic: snapshot geometry is indexed, live node evaluation stays on the caller. */
public final class PathSearchBatch {
    private static final ThreadLocal<PathSearchBatch> CURRENT = new ThreadLocal<>();
    private final Object owner;
    private final Target[] targets;
    private final FloatSpatialIndex targetIndex;
    private final ArrayList<Node> evaluated = new ArrayList<>();
    private boolean enabled = true;
    private boolean finished;

    private PathSearchBatch(Object owner, Set<Target> targets) {
        this.owner = owner;
        this.targets = targets.toArray(Target[]::new);
        int[] x = new int[targets.size()], y = x.clone(), z = x.clone();
        for (int i = 0; i < x.length; i++) {
            x[i] = this.targets[i].x; y[i] = this.targets[i].y; z[i] = this.targets[i].z;
        }
        targetIndex = new FloatSpatialIndex(x, y, z);
    }

    public static <T> T run(Object owner, Map<Target, BlockPos> targets, boolean vanillaEvaluator, Supplier<T> operation) {
        PathSearchBatch previous = CURRENT.get();
        CURRENT.remove();
        try {
            if (previous != null) previous.finish();
            if (!PerformanceSettings.PATH_INDEX || !vanillaEvaluator || targets.size() < 32)
                return operation.get();
            for (Target target : targets.keySet())
                if (target.getClass() != Target.class) return operation.get();
            PathSearchBatch batch = new PathSearchBatch(owner, targets.keySet());
            CURRENT.set(batch);
            try {
                T result = operation.get();
                batch.finish();
                return result;
            } catch (RuntimeException | Error failure) {
                // Vanilla updates targets eagerly, including evaluations preceding a failed search.
                try { batch.restoreTargets(); }
                catch (RuntimeException | Error cleanup) {
                    if (cleanup != failure) failure.addSuppressed(cleanup);
                }
                throw failure;
            }
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    public static Float calculate(Object owner, Node node) {
        PathSearchBatch batch = CURRENT.get();
        if (batch == null || batch.owner != owner || !batch.enabled) return null;
        if (node.getClass() != Node.class || batch.evaluated.size() >= 65536) {
            batch.finish();
            return null;
        }
        batch.evaluated.add(node);
        return batch.targetIndex.distanceToNearest(node.x, node.y, node.z);
    }

    public static void finish(Object owner) {
        PathSearchBatch batch = CURRENT.get();
        if (batch != null && batch.owner == owner && batch.enabled) batch.finish();
    }

    private void finish() {
        enabled = false;
        if (finished) return;
        if (evaluated.isEmpty()) {
            finished = true;
            return;
        }
        int[] x = new int[evaluated.size()], y = x.clone(), z = x.clone();
        for (int i = 0; i < x.length; i++) {
            Node node = evaluated.get(i); x[i] = node.x; y[i] = node.y; z[i] = node.z;
        }
        FloatSpatialIndex nodes = new FloatSpatialIndex(x, y, z);
        int[] tx = new int[targets.length], ty = tx.clone(), tz = tx.clone(), nearest = tx.clone();
        for (int i = 0; i < targets.length; i++) { tx[i] = targets[i].x; ty[i] = targets[i].y; tz[i] = targets[i].z; }
        ComputeService.forEach(targets.length, 4096, (from, to) -> {
            for (int i = from; i < to; i++) nearest[i] = nodes.nearest(tx[i], ty[i], tz[i]);
        });
        // Match vanilla's first-evaluation tie and mutate each target on the calling thread.
        for (int i = 0; i < targets.length; i++) {
            Node node = evaluated.get(nearest[i]);
            targets[i].updateBest(FloatSpatialIndex.distance(tx[i], ty[i], tz[i], node.x, node.y, node.z), node);
        }
        finished = true;
        evaluated.clear();
    }

    private void restoreTargets() {
        enabled = false;
        if (finished) return;
        // This exception path needs no worker dispatch or additional geometry snapshots.
        for (int i = 0; i < evaluated.size(); i++) {
            Node node = evaluated.get(i);
            for (Target target : targets) target.updateBest(node.distanceTo(target), node);
        }
        finished = true;
        evaluated.clear();
    }
}
