package dev.meldrite.paper.map;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.locks.ReentrantLock;

/** Optional native backend for standard palettes and large private pixel batches. */
final class RustMapColors {
    private static final int ABI = 1;
    private static final int MIN_PIXELS = 4096;
    private static final int MAX_PIXELS = 262_144;
    private static final int MIN_COLORS = 32;
    private static final String LIBRARY_PROPERTY = "meldrite.rust.map.library";
    private static final String ENABLED_PROPERTY = "meldrite.rust.performance.enabled";
    // Admit one native batch. Contending callers continue via the bounded Java path.
    private static final ReentrantLock batch = new ReentrantLock();
    private static volatile int lanes;
    private static volatile String status = "not configured";

    private RustMapColors() { }

    static void configure(int computeThreads) {
        batch.lock();
        try {
            status = Library.STATUS;
            lanes = ("AVX2".equals(status) || "Rust scalar".equals(status))
                    ? Math.min(computeThreads, 4) : 0;
        } finally {
            batch.unlock();
        }
    }

    static void close() {
        lanes = 0; // Stop admission before waiting for the in-flight batch.
        batch.lock();
        batch.unlock(); // The scoped native workers joined when that batch released the lock.
    }

    static String status() {
        int active = lanes;
        if (active > 0) return "AVX2 (up to " + active + " lanes)";
        return "AVX2".equals(status) ? "stopped" : status;
    }

    static boolean eligible(long pixels) {
        return lanes != 0 && pixels >= MIN_PIXELS && pixels <= MAX_PIXELS;
    }

    static boolean convert(int[] pixels, VectorMapColors.PaletteSnapshot palette, byte[] result) {
        if (!eligible(pixels.length) || palette == null || palette.entries.length < MIN_COLORS
                || palette.entries.length > 256 || !batch.tryLock()) return false;
        try {
            int limit = lanes;
            if (limit == 0) return false;
            return nativeConvert(pixels, palette.packedColors(), result, limit);
        } catch (UnsatisfiedLinkError failure) {
            lanes = 0;
            status = unavailable("JNI linkage failed", failure);
            return false;
        } finally {
            batch.unlock();
        }
    }

    private static final class Library {
        private static final String STATUS = load();
    }

    private static String load() {
        if (!Boolean.getBoolean(ENABLED_PROPERTY)) return "disabled (use -rustperformance)";
        String configured = System.getProperty(LIBRARY_PROPERTY);
        if (configured == null || configured.isBlank()) return "not configured";
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        boolean supportedOs = os.startsWith("windows") || os.equals("linux") || os.startsWith("mac");
        boolean supportedArch = arch.equals("amd64") || arch.equals("x86_64")
                || arch.equals("aarch64") || arch.equals("arm64");
        if (Runtime.version().feature() < 21 || !supportedOs || !supportedArch)
            return unavailable("requires Java 21+ on Windows/Linux/macOS x86-64 or arm64", null);
        try {
            Path path = Path.of(configured);
            if (!path.isAbsolute()) return unavailable("library path must be absolute", null);
            System.load(path.normalize().toString());
            if (nativeAbi() != ABI) return unavailable("native ABI version mismatch", null);
            if (!nativeAvailable()) return unavailable("native conversion unavailable", null);
            return nativeHasAvx2() ? "AVX2" : "Rust scalar";
        } catch (LinkageError | SecurityException | InvalidPathException failure) {
            return unavailable("could not load " + configured, failure);
        }
    }

    private static String unavailable(String reason, Throwable failure) {
        var logger = System.getLogger("Meldrite.RustMapColors");
        String message = "Rust map colors unavailable: " + reason + "; using Java";
        if (failure == null) logger.log(System.Logger.Level.WARNING, message);
        else logger.log(System.Logger.Level.WARNING, message, failure);
        return "unavailable: " + reason;
    }

    private static native int nativeAbi();
    private static native boolean nativeAvailable();
    private static native boolean nativeHasAvx2();
    private static native boolean nativeConvert(int[] pixels, int[] palette, byte[] output, int lanes);
}
