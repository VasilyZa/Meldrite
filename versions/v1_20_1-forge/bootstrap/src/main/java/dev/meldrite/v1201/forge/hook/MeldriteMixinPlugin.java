package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.compat.NativeMixinPluginSupport;
import dev.meldrite.v1201.forge.bootstrap.ForgeRuntimeMappings;
import dev.meldrite.v1201.forge.compat.ForgeItemStackAccessTransform;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Binds shared API transforms before Forge defines the authoritative API classes. */
public final class MeldriteMixinPlugin implements IMixinConfigPlugin {
    @Override
    public void onLoad(String mixinPackage) {
        dev.meldrite.v1201.console.ConsoleText.registerLoaderPrefixes(
                new String[]{"ModLauncher", "net.minecraftforge.", "cpw.mods.", "org.spongepowered."},
                new String[]{"cpw.mods.", "net.minecraftforge.eventbus.", "net.minecraftforge.fml.", "org.spongepowered.asm."});
        dev.meldrite.v1201.console.ConsoleLogging.install();
        var metadata = net.minecraftforge.fml.loading.LoadingModList.get().getModFileById("meldrite")
                .getMods().stream().filter(mod -> mod.getModId().equals("meldrite")).findFirst().orElseThrow();
        dev.meldrite.bootstrap.StartupBanner.print(metadata.getVersion().toString(),
                org.apache.logging.log4j.LogManager.getLogger("Meldrite")::info);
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
        // The declared targets require no cross-configuration coordination.
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        NativeMixinPluginSupport.preApply(targetClass, mixinClassName, ForgeRuntimeMappings::current);
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (mixinClassName.endsWith(".ItemStackPaperAccessMixin")) {
            ForgeItemStackAccessTransform.apply(targetClass);
        }
    }
}
