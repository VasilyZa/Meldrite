package dev.meldrite.v1201.forge.launch;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.spi.FileSystemProvider;
import java.security.ProtectionDomain;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.stream.Collectors;

/** Binds the locked BootstrapLauncher to the dynamically installed Forge parent layer. */
public final class ForgeBootstrap {
    private static final String LAUNCHER = "cpw.mods.bootstraplauncher.BootstrapLauncher";

    private ForgeBootstrap() { }

    public static ModuleLayer parentLayer() {
        ModuleLayer layer = ForgeBootstrap.class.getModule().getLayer();
        if (layer == null) throw new IllegalStateException("FORGE_BOOTSTRAP_MODULE_LAYER_REQUIRED");
        return layer;
    }

    public static void launch(Instrumentation instrumentation, String mainClass, String[] arguments) throws Throwable {
        if (!LAUNCHER.equals(mainClass)) throw new IllegalArgumentException("Unexpected Forge bootstrap entry " + mainClass);
        ModuleLayer layer = parentLayer();
        installFileSystemProviders(instrumentation, layer);
        Module launcherModule = layer.findModule("cpw.mods.bootstraplauncher").orElseThrow();
        instrumentation.redefineModule(launcherModule, Set.of(ForgeBootstrap.class.getModule()),
                Map.of(), Map.of(), Set.of(), Map.of());
        ClassLoader loader = layer.findLoader(launcherModule.getName());
        var binding = new LayerBinding(loader);
        Class<?> launcher;
        instrumentation.addTransformer(binding);
        try {
            launcher = Class.forName(mainClass, false, loader);
        } finally {
            instrumentation.removeTransformer(binding);
        }
        if (!binding.applied) {
            throw new IllegalStateException("FORGE_BOOTSTRAP_LAYER_BINDING_FAILED", binding.failure);
        }
        try {
            launcher.getMethod("main", String[].class).invoke(null, (Object) arguments);
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    private static void installFileSystemProviders(Instrumentation instrumentation, ModuleLayer layer)
            throws ReflectiveOperationException {
        var installedProviders = FileSystemProvider.installedProviders();
        var providers = ServiceLoader.load(layer, FileSystemProvider.class).stream()
                .filter(provider -> provider.type().getModule().getLayer() == layer)
                .map(provider -> installedProviders.stream().filter(installed -> installed.getClass() == provider.type())
                        .findFirst().orElseGet(provider::get))
                .collect(Collectors.toMap(FileSystemProvider::getScheme, provider -> provider));
        if (!providers.keySet().equals(Set.of("union", "jij", "path"))) {
            throw new IllegalStateException("Unexpected Forge file system providers " + providers.keySet());
        }
        if (installedProviders.containsAll(providers.values())) return;

        // An earlier NIO lookup can prime the cache before the Forge module layer exists.
        // SecureJarHandler and JarJar use global URI lookup, so register any missing providers.
        Module javaBase = FileSystemProvider.class.getModule();
        instrumentation.redefineModule(javaBase, Set.of(), Map.of(),
                Map.of("java.nio.file.spi", Set.of(ForgeBootstrap.class.getModule())), Set.of(), Map.of());
        var lock = FileSystemProvider.class.getDeclaredField("lock");
        var installed = FileSystemProvider.class.getDeclaredField("installedProviders");
        lock.setAccessible(true);
        installed.setAccessible(true);
        synchronized (lock.get(null)) {
            var merged = new ArrayList<>(FileSystemProvider.installedProviders());
            for (var provider : providers.values()) {
                var existing = merged.stream().filter(entry -> entry.getScheme().equalsIgnoreCase(provider.getScheme()))
                        .findFirst().orElse(null);
                if (existing == null) {
                    merged.add(provider);
                } else if (existing.getClass() != provider.getClass()) {
                    throw new IllegalStateException("Forge file system scheme already installed: " + provider.getScheme());
                }
            }
            installed.set(null, List.copyOf(merged));
        }
    }

    static byte[] bindParentLayer(byte[] original) {
        var type = new ClassNode();
        new ClassReader(original).accept(type, 0);
        if (!LAUNCHER.replace('.', '/').equals(type.name)) {
            throw new IllegalArgumentException("Unexpected Forge bootstrap class " + type.name);
        }
        var main = type.methods.stream()
                .filter(method -> method.name.equals("main") && method.desc.equals("([Ljava/lang/String;)V"))
                .findFirst().orElseThrow(() -> new IllegalStateException("Missing BootstrapLauncher main method"));
        int layerBindings = 0;
        for (var instruction : main.instructions) {
            if (instruction instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC
                    && call.owner.equals("java/lang/ModuleLayer")
                    && call.name.equals("boot") && call.desc.equals("()Ljava/lang/ModuleLayer;")) {
                call.owner = Type.getInternalName(ForgeBootstrap.class);
                call.name = "parentLayer";
                layerBindings++;
            }
        }
        if (layerBindings != 3) {
            throw new IllegalStateException("Expected three BootstrapLauncher 1.1.2 parent layer bindings, found " + layerBindings);
        }
        var writer = new ClassWriter(0);
        type.accept(writer);
        return writer.toByteArray();
    }

    private static final class LayerBinding implements ClassFileTransformer {
        private final ClassLoader loader;
        private boolean applied;
        private Throwable failure;

        private LayerBinding(ClassLoader loader) { this.loader = loader; }

        @Override public byte[] transform(ClassLoader definingLoader, String name, Class<?> redefined,
                                          ProtectionDomain domain, byte[] bytes) {
            if (definingLoader != loader || !LAUNCHER.replace('.', '/').equals(name)) return null;
            try {
                byte[] transformed = bindParentLayer(bytes);
                applied = true;
                return transformed;
            } catch (RuntimeException | LinkageError rejected) {
                // Transformer exceptions are ignored by the JVM. launch() checks this before initializing the class.
                failure = rejected;
                return null;
            }
        }
    }
}
