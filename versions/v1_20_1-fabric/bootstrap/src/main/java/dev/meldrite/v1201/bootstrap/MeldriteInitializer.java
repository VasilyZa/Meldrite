package dev.meldrite.v1201.bootstrap;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.MinecraftServer;

/** Fabric entrypoint; it only routes lifecycle callbacks to the version composition root. */
public final class MeldriteInitializer implements ModInitializer {
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("Meldrite");
    private volatile VersionComposition composition;
    private volatile dev.meldrite.bootstrap.StartupWatchdog startupWatchdog;
    private volatile dev.meldrite.v1201.compat.NativeAbiAuditExecutor abiAudits;

    @Override
    public void onInitialize() {
        dev.meldrite.v1201.console.ConsoleLogging.install();
        dev.meldrite.v1201.compat.NativeBiomeValues.bindDownfallReader(biome -> biome.climateSettings.downfall());
        dev.meldrite.v1201.compat.NativeServerStatus.bindResponseFactory((original, description, players, version, favicon) ->
                new net.minecraft.network.protocol.status.ServerStatus(description, players, version, favicon,
                        original.enforcesSecureChat()));
        dev.meldrite.v1201.compat.NativeRecipeIngredients.bind(new dev.meldrite.v1201.compat.FabricRecipeIngredients());
        dev.meldrite.v1201.compat.FabricPermissionBridge.install();
        net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
                MeldriteCommands.register(dispatcher, () -> {
                    VersionComposition current = composition;
                    return current == null ? null : current.workerStatus();
                }, () -> abiAudits));
        ServerLifecycleEvents.SERVER_STARTING.register(this::starting);
        ServerLifecycleEvents.SERVER_STARTED.register(this::started);
        ServerLifecycleEvents.SERVER_STOPPING.register(this::stopping);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
            VersionComposition current = composition;
            if (success && current != null) current.resourcesReloaded();
        });
        ServerTickEvents.START_SERVER_TICK.register(server -> {
            VersionComposition current = composition;
            if (current != null) current.tick();
        });
    }

    private void starting(MinecraftServer server) {
        try {
            startupWatchdog = new dev.meldrite.bootstrap.StartupWatchdog(Thread.currentThread(), LOGGER::warn);
            abiAudits = new dev.meldrite.v1201.compat.NativeAbiAuditExecutor();
            composition = VersionComposition.start(server);
            startupWatchdog.stage("world and spawn preparation");
        } catch (Throwable failure) {
            closeStartupWatchdog();
            closeAbiAudits();
            String code = failure instanceof dev.meldrite.bootstrap.DistributionVerifier.Rejected rejected
                    ? rejected.code() : "BOOTSTRAP_FAILURE";
            VersionComposition.emit("status", code);
            VersionComposition.emit("error", failure.toString());
            LOGGER.error("Meldrite bootstrap failed", failure);
            server.halt(false);
        }
    }

    private void started(MinecraftServer server) {
        VersionComposition current = composition;
        if (current == null) return;
        try {
            var watchdog = startupWatchdog;
            if (watchdog != null) watchdog.stage("POSTWORLD plugins and world publication");
            current.worldsReady();
        } catch (Throwable failure) {
            VersionComposition.emit("status", "STARTUP_FAILURE");
            VersionComposition.emit("error", failure.toString());
            LOGGER.error("Meldrite world startup failed", failure);
            server.halt(false);
        } finally { closeStartupWatchdog(); }
    }

    private void closeStartupWatchdog() {
        var watchdog = startupWatchdog;
        startupWatchdog = null;
        if (watchdog != null) watchdog.close();
    }

    private void stopping(MinecraftServer server) {
        closeStartupWatchdog();
        closeAbiAudits();
        VersionComposition current = composition;
        if (current == null) return;
        try {
            current.close();
        } catch (Throwable failure) {
            VersionComposition.emit("error", failure.toString());
            LOGGER.error("Meldrite shutdown failed", failure);
        } finally {
            composition = null;
        }
    }

    private void closeAbiAudits() {
        var audits = abiAudits;
        abiAudits = null;
        if (audits != null) audits.close();
    }
}
