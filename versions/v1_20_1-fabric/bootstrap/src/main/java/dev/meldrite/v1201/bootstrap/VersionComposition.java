package dev.meldrite.v1201.bootstrap;

import dev.meldrite.bootstrap.BootstrapCoordinator;
import dev.meldrite.bootstrap.DistributionVerifier;
import dev.meldrite.bridge.BridgeBundle;
import dev.meldrite.foundation.BuildTarget;
import dev.meldrite.plugin.spi.NativeRoute;
import dev.meldrite.v1201.bridge.VersionBridgeBundle;
import net.minecraft.server.MinecraftServer;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Fabric lifecycle, namespace and distribution binding for the shared native host. */
public final class VersionComposition implements AutoCloseable {
    public static final BuildTarget TARGET = new BuildTarget("1.20.1", "fabric");
    public static final String PROFILE = "paper-1.20.1";
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("Meldrite");
    private static final DistributionVerifier VERIFIER = new DistributionVerifier();
    private final NativeServerComposition host;

    private VersionComposition(NativeServerComposition host) { this.host = host; }

    public static VersionComposition start(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("FABRIC_BOOTSTRAP_OFF_PRIMARY");
        var bridges = VersionBridgeBundle.create(server);
        NativeRoute route;
        NativeGlobalLibraryAccess libraries;
        try {
        var loader = FabricLoader.getInstance();
        String namespace = loader.getMappingResolver().getCurrentRuntimeNamespace();
        LOGGER.info("Meldrite runtime: target={} profile={} namespace={} minecraftVersion={} javaFeature={} loaderVersion={} fabricApiVersion={}",
                TARGET.id(), PROFILE, namespace, server.getServerVersion(), Runtime.version().feature(),
                loader.getModContainer("fabricloader").orElseThrow().getMetadata().getVersion().getFriendlyString(),
                loader.getModContainer("fabric-api").orElseThrow().getMetadata().getVersion().getFriendlyString());
        var verifier = new DistributionVerifier.Manifest("mc-" + TARGET.id(), TARGET.minecraftVersion(), PROFILE,
                17, loader.isDevelopmentEnvironment() ? "named" : "intermediary",
                Set.of("execution.primary", "server.lifecycle.start-stop", "events.block-break", "hook.block-break.pre-commit"),
                Set.of("execution", "serverLifecycle", "eventIngress", "world", "entity"));
        var environment = environment(bridges.bundle(), server, namespace);
        VERIFIER.verify(verifier, environment, TARGET, new BuildTarget(environment.minecraftVersion(), "fabric"));

            route = nativeRoute(loader);
            libraries = new NativeGlobalLibraryAccess();
        } catch (Throwable failure) {
            try { bridges.close(); } catch (Throwable cleanup) { failure.addSuppressed(cleanup); }
            if (failure instanceof RuntimeException runtime) throw runtime;
            if (failure instanceof Error error) throw error;
            throw new IllegalStateException("PROFILE_BOOTSTRAP_FAILED", failure);
        }
        return new VersionComposition(NativeServerComposition.start(server, TARGET, bridges, route, libraries));
    }

    public void worldsReady() { host.worldsReady(); }
    public BootstrapCoordinator.Phase phase() { return host.phase(); }
    public void syncCommands() { host.syncCommands(); }
    public void resourcesReloaded() { host.resourcesReloaded(); }
    public void tick() { host.tick(); }
    public String workerStatus() { return host.workerStatus(); }
    public MinecraftServer server() { return host.server(); }
    @Override public void close() { host.close(); }

    static void emit(String kind, String value) {
        if ("error".equals(kind)) LOGGER.error("Meldrite error: {}", value);
        else LOGGER.info("Meldrite {}: {}", kind, value);
    }

    private static DistributionVerifier.Environment environment(BridgeBundle bundle, MinecraftServer server, String namespace) {
        Set<String> capabilities = bundle.capabilities().names();
        Set<String> ports = new HashSet<>();
        if (bundle.execution().isPresent()) ports.add("execution");
        if (bundle.eventIngress().isPresent()) ports.add("eventIngress");
        if (bundle.world().isPresent()) ports.add("world");
        if (bundle.entity().isPresent()) ports.add("entity");
        if (bundle.serverLifecycle().isPresent()) ports.add("serverLifecycle");
        return new DistributionVerifier.Environment(server.getServerVersion(), configured(PROFILE, "MELDRITE_PROFILE"),
                runtimeJava(), namespace, duplicateSharedApis(), capabilities, ports);
    }

    private static Set<String> duplicateSharedApis() {
        try {
            Enumeration<URL> resources = VersionComposition.class.getClassLoader()
                    .getResources("net/kyori/adventure/text/Component.class");
            int count = 0;
            while (resources.hasMoreElements()) {
                resources.nextElement();
                count++;
            }
            return count > 1 ? Set.of("adventure") : Set.of();
        } catch (IOException failure) {
            throw new IllegalStateException("SHARED_API_SCAN_FAILED", failure);
        }
    }

    private static String configured(String fallback, String environmentName) {
        String property = System.getProperty(environmentName);
        if (property != null && !property.isBlank()) return property;
        String environment = System.getenv(environmentName);
        return environment == null || environment.isBlank() ? fallback : environment;
    }

    private static int runtimeJava() {
        String version = System.getProperty("java.specification.version", "17");
        if (version.startsWith("1.")) version = version.substring(2);
        int separator = version.indexOf('.');
        if (separator >= 0) version = version.substring(0, separator);
        return Integer.parseInt(version);
    }

    private static NativeRoute nativeRoute(FabricLoader loader) throws IOException {
        ClassLoader runtime = VersionComposition.class.getClassLoader();
        var mappings = loader.getMappingResolver();
        var namespace = NativeRuntimeMappings.current();
        dev.meldrite.paper.compat.LegacyMappings.bindRuntime(namespace);
        net.fabricmc.loader.impl.launch.FabricLauncherBase.getLauncher().addToClassPath(
                NativeReflectionMappings.archive(Path.of("cache/meldrite/reflection-mappings", TARGET.id())));
        return NativePluginRoute.create(runtime, namespace, name -> {
            if (!name.startsWith("net.minecraft.")) return null;
            for (String source : List.of("named", "official")) {
                if (!mappings.getNamespaces().contains(source)) continue;
                try {
                    String mapped = mappings.mapClassName(source, name);
                    if (mapped != null && !mapped.isBlank()) {
                        try { runtime.loadClass(mapped); return mapped; } catch (ClassNotFoundException ignored) { }
                    }
                } catch (RuntimeException ignored) {
                    // The current loader may not publish every optional namespace.
                }
            }
            return null;
        });
    }
}
