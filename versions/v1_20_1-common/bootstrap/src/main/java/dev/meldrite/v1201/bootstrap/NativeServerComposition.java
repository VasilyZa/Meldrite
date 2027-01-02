package dev.meldrite.v1201.bootstrap;

import dev.meldrite.bootstrap.BootstrapCoordinator;
import dev.meldrite.foundation.BuildTarget;
import dev.meldrite.paper.bootstrap.ProfileBootstrap;
import dev.meldrite.paper.compat.LegacyPluginRemapping;
import dev.meldrite.plugin.spi.NativeRoute;
import dev.meldrite.v1201.bridge.NativeRegistrySnapshot;
import dev.meldrite.v1201.bridge.VersionBridgeBundle;
import net.minecraft.server.MinecraftServer;
import dev.meldrite.plugin.spi.GlobalLibraryAccess;

import java.nio.file.Path;
import java.util.List;

/** V1 composition root. All native objects enter the neutral runtime through this class. */
public final class NativeServerComposition implements AutoCloseable {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("Meldrite");
    private final MinecraftServer server;
    private final VersionBridgeBundle.Composition bridges;
    private final BootstrapCoordinator coordinator;
    private final ProfileBootstrap profile;
    private boolean started;
    private boolean readyInProgress;
    private boolean closed;

    private NativeServerComposition(MinecraftServer server, VersionBridgeBundle.Composition bridges,
                               BootstrapCoordinator coordinator, ProfileBootstrap profile) {
        this.server = server;
        this.bridges = bridges;
        this.coordinator = coordinator;
        this.profile = profile;
    }

    public static NativeServerComposition start(MinecraftServer server, BuildTarget target,
                                                VersionBridgeBundle.Composition bridges, NativeRoute nativeRoute,
                                                GlobalLibraryAccess globalLibraries) {
        if (!server.isSameThread()) throw new IllegalStateException("NATIVE_BOOTSTRAP_OFF_PRIMARY");
        var coordinator = new BootstrapCoordinator(bridges.execution(), phase -> { });
        coordinator.own(bridges);
        boolean librariesTransferred = false;
        try {
            dev.meldrite.paper.compat.DedicatedServerFacade.bind(server);
            dev.meldrite.v1201.compat.NativeMaterialProjection.bind();
            dev.meldrite.v1201.compat.NativeEntityTypeProjection.bind();
            dev.meldrite.v1201.compat.NativeRegistryEnumProjection.bind(server);
            dev.meldrite.paper.facade.PlayerProfileAdapter.bind(new dev.meldrite.v1201.compat.NativeProfileBridge(server));
            dev.meldrite.v1201.compat.NativeRegistryBinding.bind(server);
            dev.meldrite.v1201.compat.NativeItemBridge.bind();
            coordinator.distributionVerified();
            coordinator.transformsRegistered();
            coordinator.servicesBound();
            Path serverDirectory = Path.of(".").toAbsolutePath().normalize();
            var routes = List.of(nativeRoute);
            var remapping = new LegacyPluginRemapping(target);
            librariesTransferred = true;
            ProfileBootstrap profile = ProfileBootstrap.create(bridges.bundle(), serverDirectory, routes,
                    (context, runtime) -> new org.bukkit.craftbukkit.v1_20_R1.CraftServer(context, runtime,
                            (net.minecraft.server.dedicated.DedicatedServer) server), globalLibraries, remapping);
            coordinator.own(profile);
            coordinator.own(dev.meldrite.v1201.compat.NativePlayerLoginEvents.bind(server));
            dev.meldrite.v1201.compat.NativeCraftFacades.install(profile.facadeContext(), bridges.entities(), bridges.worlds());
            var craftServer = (org.bukkit.craftbukkit.v1_20_R1.CraftServer) profile.facadeContext().server();
            dev.meldrite.v1201.compat.NativeWorldSettings.reloadDefaults(server);
            craftServer.bindWorldLifecycle(new dev.meldrite.v1201.compat.NativeWorldLifecycle(craftServer, profile, bridges.worlds()));
            dev.meldrite.v1201.compat.NativePotionProjection.install();
            dev.meldrite.v1201.compat.NativeEnchantmentProjection.install();
            dev.meldrite.v1201.compat.NativeScoreboardBinding.bind(server);
            org.bukkit.util.permissions.DefaultPermissions.registerCorePermissions();
            bridges.gateway().install(profile.eventIngress());
            coordinator.pluginsDiscovered();
            profile.discover();
            coordinator.pluginBootstrap();
            profile.bootstrapPlugins();
            coordinator.pluginsLoaded();
            profile.loadPlugins();
            coordinator.startupEnabled();
            profile.enableStartup();
            craftServer.refreshHelpMap();
            emit("status", "STARTING");
            return new NativeServerComposition(server, bridges, coordinator, profile);
        } catch (Throwable failure) {
            if (!librariesTransferred && globalLibraries != null) {
                try { globalLibraries.close(); }
                catch (Throwable cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            }
            try {
                coordinator.close();
            } catch (Throwable cleanup) {
                if (cleanup != failure) failure.addSuppressed(cleanup);
            }
            if (failure instanceof RuntimeException runtime) throw runtime;
            if (failure instanceof Error error) throw error;
            throw new IllegalStateException("PROFILE_BOOTSTRAP_FAILED", failure);
        }
    }

    public void worldsReady() {
        primary();
        if (started || closed || readyInProgress) return;
        readyInProgress = true;
        try {
            try {
                int hookBindings = NativeHookHealth.verify(server, bridges.gateway());
                LOGGER.info("Meldrite hook health checked (scope=metadata-only, gateway=bound, native-bindings={})",
                        hookBindings);
            } catch (RuntimeException | LinkageError failure) {
                LOGGER.error("Meldrite hook health failed (native scope=metadata-only)", failure);
                throw failure;
            }
            profile.worldsReady();
            if (closed) return;
            if (profile.facadeContext().server() instanceof org.bukkit.craftbukkit.v1_20_R1.CraftServer craftServer) {
                craftServer.refreshHelpMap();
                craftServer.syncCommands();
            }
            if (closed) return;
            coordinator.worldsReady();
            coordinator.ready();
            started = true;
            bridges.lifecycle().signalReady();
            if (!closed) emit("status", "READY");
        } catch (RuntimeException | Error failure) {
            try { close(); }
            catch (Throwable cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            throw failure;
        } finally {
            readyInProgress = false;
        }
    }

    public BootstrapCoordinator.Phase phase() {
        return coordinator.phase();
    }

    public void syncCommands() {
        primary();
        if (started && profile.facadeContext().server() instanceof org.bukkit.craftbukkit.v1_20_R1.CraftServer craftServer) {
            craftServer.syncCommands();
        }
    }

    public void resourcesReloaded() {
        primary();
        if (closed) return;
        dev.meldrite.v1201.compat.NativeRegistryEnumProjection.refreshBiomes(server);
        var prepared = bridges.registry().prepareReload(NativeRegistrySnapshot.capture(server));
        bridges.registry().commitReload(prepared);
        syncCommands();
    }

    public void tick() {
        primary();
        if (started && coordinator.phase() == BootstrapCoordinator.Phase.READY) profile.tick();
    }

    public String workerStatus() {
        return profile.workerStatus() + "\n" + dev.meldrite.v1201.compat.NativePluginChannels.statistics()
                + "\n" + dev.meldrite.v1201.perf.ChunkHolderSnapshot.statistics();
    }

    @Override
    public void close() {
        primary();
        if (closed) return;
        closed = true;
        started = false;
        try (coordinator) {
            var facade = profile.facadeContext().server();
            ((dev.meldrite.paper.facade.ServerAdapter) facade).markStopping();
            var message = facade.shutdownMessage();
            var reason = message == null ? net.minecraft.network.chat.Component.translatable("multiplayer.disconnect.server_shutdown")
                    : dev.meldrite.v1201.compat.NativeChatMessage.text(message);
            dev.meldrite.v1201.compat.NativeServerShutdown.disconnectPlayers(server, reason);
        } finally {
            emit("status", coordinator.phase() == BootstrapCoordinator.Phase.STOPPED ? "STOPPED" : "FAILED");
        }
    }

    private void primary() {
        if (!bridges.execution().isPrimaryThread()) throw new IllegalStateException("NATIVE_BOOTSTRAP_OFF_PRIMARY");
    }

    private static void emit(String kind, String value) {
        if ("error".equals(kind)) LOGGER.error("Meldrite error: {}", value);
        else LOGGER.info("Meldrite {}: {}", kind, value);
    }

    public MinecraftServer server() {
        return server;
    }

    public dev.meldrite.bridge.BridgeBundle bundle() {
        return bridges.bundle();
    }
}
