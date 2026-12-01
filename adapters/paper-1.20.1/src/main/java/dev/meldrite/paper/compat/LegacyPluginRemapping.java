package dev.meldrite.paper.compat;

import dev.meldrite.foundation.BuildTarget;
import dev.meldrite.plugin.spi.TransformContext;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/** Paper 1.20.1 compatibility pipeline using the Target-bound runtime namespace. */
public final class LegacyPluginRemapping implements PluginRemapping {
    private final String pluginKeyPrefix;

    /** Retains the original plugin-keyed metadata scope for existing hosts. */
    public LegacyPluginRemapping() {
        pluginKeyPrefix = "";
    }

    /** Scopes plugin declarations, hierarchy and lookup caches to a Minecraft/Loader pair. */
    public LegacyPluginRemapping(BuildTarget target) {
        pluginKeyPrefix = Objects.requireNonNull(target).id() + ":";
    }

    @Override
    public boolean requiresInternalAccess(String pluginId, Path plugin, List<Path> libraries) throws IOException {
        return InternalAccessDetector.requiresRemapping(pluginKeyPrefix + pluginId, plugin, libraries);
    }

    @Override
    public void prepareLibrary(Path source, TransformContext context) throws IOException {
        InternalAccessDetector.indexLibrary(pluginKeyPrefix + context.pluginId(), source);
    }

    @Override
    public byte[] apply(byte[] bytes, TransformContext context) {
        TransformContext mappingContext = mappingContext(context);
        return new LegacyNameTransform().apply(new EntityAbiTransform().apply(
                new LegacyTextConstructorTransform().apply(bytes, mappingContext), mappingContext), mappingContext);
    }

    private TransformContext mappingContext(TransformContext context) {
        if (pluginKeyPrefix.isEmpty()) return context;
        if (context == null) return new TransformContext(pluginKeyPrefix, TransformContext.Access.INTERNAL);
        return new TransformContext(pluginKeyPrefix + context.pluginId(), context.access());
    }
}
