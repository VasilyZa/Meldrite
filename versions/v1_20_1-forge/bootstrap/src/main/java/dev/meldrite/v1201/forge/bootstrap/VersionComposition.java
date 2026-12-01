package dev.meldrite.v1201.forge.bootstrap;

import dev.meldrite.bootstrap.DistributionVerifier;
import dev.meldrite.bridge.BridgeBundle;
import dev.meldrite.foundation.BuildTarget;
import dev.meldrite.plugin.spi.NativeRoute;
import dev.meldrite.v1201.bootstrap.NativePluginRoute;
import dev.meldrite.v1201.bootstrap.NativeReflectionMappings;
import dev.meldrite.v1201.bootstrap.NativeServerComposition;
import dev.meldrite.v1201.bridge.VersionBridgeBundle;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.fml.loading.FMLLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Objects;
import java.util.Set;
import java.nio.file.Path;

/** Binds the native ports implemented by this target to the shared bridge contract. */
public final class VersionComposition implements AutoCloseable {
    public static final BuildTarget TARGET = new BuildTarget("1.20.1", "forge");
    public static final String PROFILE = "paper-1.20.1";
    private static final Logger LOGGER = LoggerFactory.getLogger("Meldrite");
    private final NativeServerComposition host;

    private VersionComposition(NativeServerComposition host) {
        this.host = host;
    }

    public static VersionComposition start(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        if (!server.isSameThread()) throw new IllegalStateException("FORGE_BOOTSTRAP_OFF_PRIMARY");
        var bridges = VersionBridgeBundle.create(server, Set.of("events.block-break", "hook.block-break.pre-commit"));
        ForgeGlobalLibraryAccess libraries = null;
        NativeRoute route;
        try {
            String namespace = FMLLoader.getNaming();
            var expected = new DistributionVerifier.Manifest("mc-" + TARGET.id(), "1.20.1", PROFILE, 17,
                    FMLLoader.isProduction() ? "srg" : "mcp",
                    Set.of("execution.primary", "server.lifecycle.start-stop"),
                    Set.of("execution", "serverLifecycle"));
            var environment = new DistributionVerifier.Environment(server.getServerVersion(), PROFILE,
                    Runtime.version().feature(), namespace, Set.of(), bridges.bundle().capabilities().names(),
                    Set.of("execution", "serverLifecycle"));
            new DistributionVerifier().verify(expected, environment, TARGET,
                    new BuildTarget(FMLLoader.versionInfo().mcVersion(), "forge"));
            LOGGER.info("Meldrite native bootstrap target={} profile={} namespace={} forge={} capabilities={}",
                    TARGET.id(), PROFILE, namespace, FMLLoader.versionInfo().forgeVersion(),
                    bridges.bundle().capabilities().names());
            var mappings = ForgeRuntimeMappings.bind();
            dev.meldrite.v1201.compat.NativeBrewing.bindLoaderRegistry();
            libraries = new ForgeGlobalLibraryAccess();
            libraries.publish(NativeReflectionMappings.archive(Path.of("cache/meldrite/reflection-mappings", TARGET.id())));
            route = NativePluginRoute.create(libraries.runtimeLoader(), mappings, platformExports());
        } catch (Throwable failed) {
            if (libraries != null) {
                try { libraries.close(); }
                catch (Throwable cleanup) { failed.addSuppressed(cleanup); }
            }
            try {
                bridges.close();
            } catch (RuntimeException | Error cleanup) {
                failed.addSuppressed(cleanup);
            }
            if (failed instanceof RuntimeException runtime) throw runtime;
            if (failed instanceof Error error) throw error;
            throw new IllegalStateException("FORGE_BOOTSTRAP_FAILED", failed);
        }
        return new VersionComposition(NativeServerComposition.start(server, TARGET, bridges, route, libraries));
    }

    public MinecraftServer server() { return host.server(); }

    private static java.util.function.Function<String, String> platformExports() {
        var packages = new java.util.HashSet<String>();
        var pending = new java.util.ArrayDeque<ModuleLayer>();
        var visited = new java.util.HashSet<ModuleLayer>();
        pending.add(FMLLoader.getGameLayer());
        while (!pending.isEmpty()) {
            ModuleLayer layer = pending.removeFirst();
            if (!visited.add(layer)) continue;
            for (Module module : layer.modules()) {
                if (module != VersionComposition.class.getModule()) packages.addAll(module.getPackages());
            }
            pending.addAll(layer.parents());
        }
        Set<String> exports = Set.copyOf(packages);
        return name -> {
            int separator = name.lastIndexOf('.');
            return separator >= 0 && exports.contains(name.substring(0, separator)) ? name : null;
        };
    }

    public BridgeBundle bundle() { return host.bundle(); }

    public void ready() {
        host.worldsReady();
    }

    public void tick() { host.tick(); }

    public void resourcesReloaded() { host.resourcesReloaded(); }

    public String workerStatus() { return host.workerStatus(); }

    @Override
    public void close() {
        host.close();
    }
}
