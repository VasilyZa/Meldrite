package dev.meldrite.v1201.forge.bootstrap;

import cpw.mods.cl.ModuleClassLoader;
import dev.meldrite.bootstrap.DependencyInstaller;
import dev.meldrite.plugin.classloading.JvmClassPath;
import dev.meldrite.plugin.spi.ClassTransform;
import dev.meldrite.plugin.spi.GlobalLibraryAccess;
import dev.meldrite.plugin.spi.TransformContext;
import sun.misc.Unsafe;

import java.io.IOException;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarFile;

/** Publishes prepared global libraries through Forge's existing fallback boundary. */
final class ForgeGlobalLibraryAccess implements GlobalLibraryAccess {
    private final ModuleClassLoader runtime;
    private final ClassLoader previousFallback;
    private final PreparedLibraries libraries;
    private final ClassLoader fallback;
    private boolean closed;

    ForgeGlobalLibraryAccess() throws Exception {
        ClassLoader loader = ForgeGlobalLibraryAccess.class.getClassLoader();
        if (!(loader instanceof ModuleClassLoader modules)) {
            throw new IOException("FORGE_MODULE_LOADER_REQUIRED: " + loader);
        }
        runtime = modules;
        previousFallback = fallback(runtime);
        libraries = new PreparedLibraries(runtime);
        try {
            var manifest = new Properties();
            try (var input = runtime.getResourceAsStream("meldrite/forge/runtime-libraries.properties")) {
                if (input == null) throw new IOException("FORGE_RUNTIME_LIBRARIES_MANIFEST_MISSING");
                manifest.load(input);
            }
            for (Path archive : DependencyInstaller.install(manifest, Path.of(".").toAbsolutePath().normalize())) {
                libraries.append(archive);
            }
        } catch (Throwable failed) {
            try { libraries.close(); }
            catch (Throwable cleanup) { failed.addSuppressed(cleanup); }
            throw failed;
        }
        fallback = new ClassLoader(previousFallback) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                try { return libraries.localClass(name); }
                catch (ClassNotFoundException absent) { return super.loadClass(name, resolve); }
            }

            @Override protected URL findResource(String name) { return libraries.findResource(name); }
        };
        runtime.setFallbackClassLoader(fallback);
    }

    @Override public ClassLoader sourceLoader() { return libraries; }

    /** Libraries appended to the JVM host are prepared before entering the game definition realm. */
    @Override public List<Path> paths() throws IOException {
        return JvmClassPath.paths(ClassLoader.getSystemClassLoader());
    }

    // URLClassLoader also enumerates local resources, which ModuleClassLoader.getResources omits.
    @Override public ClassLoader runtimeLoader() { return libraries; }

    synchronized void publish(Path archive) throws IOException {
        ensureOpen();
        libraries.append(archive);
    }

    @Override public synchronized void append(Path source, Path prepared, ClassTransform transform,
                                              TransformContext context) throws IOException {
        ensureOpen();
        try (var jar = new JarFile(prepared.toFile(), true, JarFile.OPEN_READ, Runtime.version())) {
            for (var entry : jar.versionedStream().filter(entry -> !entry.isDirectory()
                    && entry.getName().endsWith(".class") && !entry.getName().equals("module-info.class")).toList()) {
                if (libraries.getResource(entry.getName()) != null) {
                    throw new IOException("GLOBAL_LIBRARY_DUPLICATE_DEFINITION: " + source + "!" + entry.getName());
                }
            }
        }
        libraries.append(prepared);
    }

    private void ensureOpen() throws IOException {
        if (closed) throw new IOException("FORGE_GLOBAL_LIBRARIES_CLOSED");
    }

    @Override public synchronized void close() throws IOException {
        if (closed) return;
        closed = true;
        try {
            if (fallback(runtime) == fallback) runtime.setFallbackClassLoader(previousFallback);
        } finally {
            libraries.close();
        }
    }

    /** SecureJarHandler exposes a setter only. Read the bound value once and preserve other owners. */
    private static ClassLoader fallback(ModuleClassLoader loader) throws IOException {
        try {
            Field access = Unsafe.class.getDeclaredField("theUnsafe");
            access.setAccessible(true);
            Unsafe unsafe = (Unsafe) access.get(null);
            Field field = ModuleClassLoader.class.getDeclaredField("fallbackClassLoader");
            return (ClassLoader) unsafe.getObjectVolatile(loader, unsafe.objectFieldOffset(field));
        } catch (ReflectiveOperationException | RuntimeException failure) {
            throw new IOException("FORGE_FALLBACK_LAYOUT_UNSUPPORTED", failure);
        }
    }

    private static final class PreparedLibraries extends URLClassLoader {
        static { registerAsParallelCapable(); }

        PreparedLibraries(ClassLoader runtime) { super(new URL[0], runtime); }

        void append(Path archive) throws IOException { super.addURL(archive.toUri().toURL()); }

        @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            // Delegate before taking a local class lock. Forge calls localClass through its fallback.
            try { return getParent().loadClass(name); }
            catch (ClassNotFoundException absent) { return localClass(name); }
        }

        Class<?> localClass(String name) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                return loaded == null ? super.findClass(name) : loaded;
            }
        }
    }
}
