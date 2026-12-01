package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.BridgeBundle;
import dev.meldrite.foundation.CapabilitySet;
import net.minecraft.server.MinecraftServer;

import java.util.Optional;

/** The V1 composition exposes only the ports with native evidence in this slice. */
public final class VersionBridgeBundle {
    private VersionBridgeBundle() {}

    public static Composition create(MinecraftServer server) {
        return create(server, java.util.Set.of("events.block-break", "hook.block-break.pre-commit"));
    }

    public static Composition create(MinecraftServer server, java.util.Set<String> hookCapabilities) {
        var execution = new ExecutionBridge(server);
        var lifecycle = new LifecycleBridge(server);
        var gateway = new HookGateway(server);
        var worlds = gateway.worlds();
        var entities = gateway.entities();
        var registry = new RegistryBridge(NativeRegistrySnapshot.capture(server));
        var itemCodec = new ItemNbtCodec();
        var dataFix = new NativeDataFixBridge();
        var audience = new AudienceNetworkBridge(new NativeAudienceTransport(server));
        var names = new java.util.HashSet<>(java.util.Set.of("execution.primary", "registry.snapshot",
                "item.nbt-opaque", "datafix.identity"));
        names.addAll(hookCapabilities);
        if (!disableLifecycle()) names.add("server.lifecycle.start-stop");
        var capabilities = new CapabilitySet(names);
        var bundle = new BridgeBundle(capabilities, Optional.of(execution), Optional.of(registry), Optional.of(gateway),
                Optional.of(itemCodec), Optional.of(audience), Optional.of(worlds), Optional.of(entities), Optional.empty(),
                Optional.of(dataFix), disableLifecycle() ? Optional.empty() : Optional.of(lifecycle), Optional.empty());
        return new Composition(bundle, execution, lifecycle, gateway, worlds, entities, registry, itemCodec, dataFix, audience);
    }

    private static boolean disableLifecycle() {
        String property = System.getProperty("MELDRITE_DISABLE_LIFECYCLE");
        if (property != null) return Boolean.parseBoolean(property);
        return Boolean.parseBoolean(System.getenv().getOrDefault("MELDRITE_DISABLE_LIFECYCLE", "false"));
    }

    public record Composition(BridgeBundle bundle, ExecutionBridge execution, LifecycleBridge lifecycle,
                              HookGateway gateway, NativeWorldPort worlds, NativeEntityPort entities,
                              RegistryBridge registry, ItemNbtCodec itemCodec, NativeDataFixBridge dataFix,
                              AudienceNetworkBridge audience)
            implements AutoCloseable {
        @Override
        public void close() {
            audience.close();
            gateway.close();
            lifecycle.close();
        }
    }
}
