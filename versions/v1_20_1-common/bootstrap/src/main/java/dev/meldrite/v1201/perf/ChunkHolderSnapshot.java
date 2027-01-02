package dev.meldrite.v1201.perf;

import dev.meldrite.scheduler.ComputeService;

/** Scope parallel array copying to the server's holder-map publication only. */
public final class ChunkHolderSnapshot {
    // Below ~5 MiB of array data, native clone avoids worker dispatch overhead.
    public static final int PARALLEL_THRESHOLD = 262_144;
    private static final int MAX_PARALLEL_ARRAY_LENGTH = 1 << 20;
    private static final java.util.concurrent.atomic.LongAdder COPIED_BYTES = new java.util.concurrent.atomic.LongAdder();
    private static final java.util.concurrent.atomic.LongAdder PARALLEL_COPIES = new java.util.concurrent.atomic.LongAdder();
    private static final java.util.concurrent.atomic.LongAdder LARGE_CLONES = new java.util.concurrent.atomic.LongAdder();
    private static final ThreadLocal<Integer> DEPTH = new ThreadLocal<>();

    private ChunkHolderSnapshot() { }

    public static void enter() {
        Integer depth = DEPTH.get();
        DEPTH.set(depth == null ? 1 : Math.addExact(depth, 1));
    }

    public static void exit() {
        Integer depth = DEPTH.get();
        if (depth == null || depth < 1) {
            DEPTH.remove();
            throw new IllegalStateException("CHUNK_HOLDER_SNAPSHOT_SCOPE_UNDERFLOW");
        }
        if (depth == 1) DEPTH.remove();
        else DEPTH.set(depth - 1);
    }

    public static boolean shouldCopy(int length) {
        if (length < PARALLEL_THRESHOLD) return false;
        Integer depth = DEPTH.get();
        if (depth == null || depth <= 0) return false;
        if (!PerformanceSettings.SNAPSHOT_COPY || length > MAX_PARALLEL_ARRAY_LENGTH || ComputeService.parallelism() < 2) {
            LARGE_CLONES.increment();
            return false;
        }
        var vm = Runtime.getRuntime();
        if (vm.maxMemory() - (vm.totalMemory() - vm.freeMemory()) < 64L * length) {
            LARGE_CLONES.increment();
            return false;
        }
        return true;
    }

    public static String statistics() {
        return "holder snapshots: parallel copies=" + PARALLEL_COPIES.sum() + ", primitive bytes=" + COPIED_BYTES.sum()
                + ", large native clones=" + LARGE_CLONES.sum();
    }

    public static long[] copy(long[] source) {
        PARALLEL_COPIES.increment();
        COPIED_BYTES.add((long) source.length * Long.BYTES);
        long[] target = new long[source.length];
        ComputeService.forEach(source.length, 65_536,
                (from, to) -> System.arraycopy(source, from, target, from, to - from));
        return target;
    }

    public static Object[] copy(Object[] source) {
        PARALLEL_COPIES.increment();
        // Preserve the runtime component type, including mod-supplied array subclasses.
        Object[] target = (Object[]) java.lang.reflect.Array.newInstance(
                source.getClass().getComponentType(), source.length);
        ComputeService.forEach(source.length, 65_536,
                (from, to) -> System.arraycopy(source, from, target, from, to - from));
        return target;
    }
}
