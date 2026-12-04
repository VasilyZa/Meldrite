package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.bootstrap.NativeRuntimeMappings;
import dev.meldrite.v1201.compat.NativeMixinPluginSupport;
import net.fabricmc.loader.api.FabricLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/** Adds compatibility members directly to the real game class before plugin reflection sees it. */
public final class MeldriteMixinPlugin implements IMixinConfigPlugin {
    private static final org.apache.logging.log4j.Logger LOGGER = org.apache.logging.log4j.LogManager.getLogger("Meldrite");

    @Override
    public void onLoad(String mixinPackage) {
        dev.meldrite.v1201.console.ConsoleText.registerLoaderPrefixes(
                new String[]{"FabricLoader", "FabricLoader/", "net.fabricmc.", "org.spongepowered."},
                new String[]{"net.fabricmc.loader.", "org.spongepowered.asm."});
        dev.meldrite.v1201.console.ConsoleLogging.install();
        dev.meldrite.bootstrap.StartupBanner.print(FabricLoader.getInstance()
                .getModContainer("meldrite").orElseThrow().getMetadata().getVersion().getFriendlyString(), LOGGER::info);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        NativeMixinPluginSupport.preApply(targetClass, mixinClassName, NativeRuntimeMappings::current);
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
