package dev.meldrite.v1201.bootstrap;

import dev.meldrite.foundation.BuildTarget;
import dev.meldrite.paper.compat.LegacyMappings;
import dev.meldrite.v1201.forge.bootstrap.ForgeRuntimeMappings;
import dev.meldrite.v1201.forge.bootstrap.VersionComposition;
import net.minecraftforge.fml.loading.FMLLoader;
import net.minecraftforge.fml.loading.LoadingModList;

/** Forge metadata and symbols consumed by the shared native commands and ABI audit. */
public final class NativeRuntimePlatform {
    public static final BuildTarget TARGET = VersionComposition.TARGET;
    public static final String PROFILE = VersionComposition.PROFILE;
    public static final String LOADER_NAME = "Forge";

    private NativeRuntimePlatform() { }

    public static String meldriteVersion() {
        return LoadingModList.get().getModFileById("meldrite").getMods().stream()
                .filter(mod -> mod.getModId().equals("meldrite")).findFirst().orElseThrow()
                .getVersion().toString();
    }

    public static String minecraftVersion() { return FMLLoader.versionInfo().mcVersion(); }
    public static String loaderVersion() { return FMLLoader.versionInfo().forgeVersion(); }
    public static LegacyMappings.RuntimeNamespace mappings() { return ForgeRuntimeMappings.current(); }
    public static String runtimeNamespace() { return ForgeRuntimeMappings.current().namespace(); }
}
