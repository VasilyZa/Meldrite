package dev.meldrite.v1201.bootstrap;

import dev.meldrite.foundation.BuildTarget;
import dev.meldrite.paper.compat.LegacyMappings;
import net.fabricmc.loader.api.FabricLoader;

/** Fabric metadata and symbols consumed by the shared native commands and ABI audit. */
public final class NativeRuntimePlatform {
    public static final BuildTarget TARGET = VersionComposition.TARGET;
    public static final String PROFILE = VersionComposition.PROFILE;
    public static final String LOADER_NAME = "Fabric Loader";

    private NativeRuntimePlatform() { }

    public static String meldriteVersion() { return modVersion("meldrite"); }
    public static String minecraftVersion() { return modVersion("minecraft"); }
    public static String loaderVersion() { return modVersion("fabricloader"); }

    public static LegacyMappings.RuntimeNamespace mappings() { return NativeRuntimeMappings.current(); }

    public static String runtimeNamespace() {
        return FabricLoader.getInstance().getMappingResolver().getCurrentRuntimeNamespace();
    }

    private static String modVersion(String id) {
        return FabricLoader.getInstance().getModContainer(id)
                .orElseThrow(() -> new IllegalStateException("Missing runtime mod: " + id))
                .getMetadata().getVersion().getFriendlyString();
    }
}
