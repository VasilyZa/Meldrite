package dev.meldrite.v1201.forge.bootstrap;

import dev.meldrite.v1201.bootstrap.MeldriteCommands;
import dev.meldrite.v1201.compat.ForgeRecipeIngredients;
import dev.meldrite.v1201.compat.NativeAbiAuditExecutor;
import dev.meldrite.v1201.compat.NativeRecipeIngredients;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.event.TickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Dedicated server entry point owned by Forge's normal mod lifecycle. */
@Mod("meldrite")
public final class MeldriteInitializer {
    private static final Logger LOGGER = LoggerFactory.getLogger("Meldrite");
    private static volatile VersionComposition composition;
    private static volatile NativeAbiAuditExecutor abiAudits;

    public MeldriteInitializer() {
        if (Runtime.version().feature() < 21) throw new IllegalStateException("Meldrite Forge requires Java 21 or newer");
        dev.meldrite.v1201.console.ConsoleLogging.install();
        dev.meldrite.v1201.compat.NativeBiomeValues.bindDownfallReader(biome -> biome.getModifiedClimateSettings().downfall());
        dev.meldrite.v1201.compat.NativeServerStatus.bindResponseFactory((original, description, players, version, favicon) ->
                new net.minecraft.network.protocol.status.ServerStatus(description, players, version, favicon,
                        original.enforcesSecureChat(), original.forgeData()));
        NativeRecipeIngredients.bind(new ForgeRecipeIngredients());
        dev.meldrite.v1201.compat.ForgePermissionBridge.install();
        MinecraftForge.EVENT_BUS.addListener(MeldriteInitializer::registerCommands);
        MinecraftForge.EVENT_BUS.addListener(MeldriteInitializer::starting);
        MinecraftForge.EVENT_BUS.addListener(MeldriteInitializer::started);
        MinecraftForge.EVENT_BUS.addListener(MeldriteInitializer::onServerStopping);
        MinecraftForge.EVENT_BUS.addListener(MeldriteInitializer::stopped);
        MinecraftForge.EVENT_BUS.addListener(MeldriteInitializer::tick);
    }

    private static void starting(ServerAboutToStartEvent event) {
        if (composition != null) throw new IllegalStateException("FORGE_COMPOSITION_ALREADY_BOUND");
        abiAudits = new NativeAbiAuditExecutor();
        try {
            composition = VersionComposition.start(event.getServer());
        } catch (RuntimeException | Error failure) {
            closeAbiAudits();
            throw failure;
        }
    }

    private static void registerCommands(RegisterCommandsEvent event) {
        MeldriteCommands.register(event.getDispatcher(), () -> {
            VersionComposition current = composition;
            return current == null ? null : current.workerStatus();
        }, () -> abiAudits);
    }

    private static void started(ServerStartedEvent event) {
        requireComposition(event.getServer()).ready();
    }

    private static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) requireComposition(event.getServer()).tick();
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        stopping(event.getServer());
    }

    public static void resourcesReloaded(MinecraftServer server) {
        VersionComposition current = composition;
        if (current != null && current.server() == server) current.resourcesReloaded();
    }

    /** Also called at the native stopServer boundary when startup terminates early. */
    public static void stopping(MinecraftServer server) {
        VersionComposition current = composition;
        if (current != null && current.server() != server) return;
        closeAbiAudits();
        if (current == null) return;
        try {
            current.close();
        } catch (Throwable failure) {
            // An exception from the stopServer HEAD injection would skip native world saving.
            LOGGER.error("FORGE_STOPPING_FAILURE Meldrite stopping callbacks failed, continuing native shutdown", failure);
        }
    }

    private static void stopped(ServerStoppedEvent event) {
        VersionComposition current = composition;
        if (current != null && current.server() != event.getServer()) return;
        closeAbiAudits();
        if (current == null) return;
        try {
            current.close();
        } catch (Throwable failure) {
            // Forge releases its server reference, exit latch and configs after this event returns.
            LOGGER.error("FORGE_CLOSE_FAILURE Meldrite composition cleanup failed, continuing Forge shutdown", failure);
        } finally {
            composition = null;
        }
    }

    private static void closeAbiAudits() {
        NativeAbiAuditExecutor audits = abiAudits;
        abiAudits = null;
        if (audits != null) audits.close();
    }

    private static VersionComposition requireComposition(MinecraftServer server) {
        VersionComposition current = composition;
        if (current == null || current.server() != server) {
            throw new IllegalStateException("FORGE_COMPOSITION_NOT_BOUND");
        }
        return current;
    }
}
