package dev.meldrite.paper.compat;

import dev.meldrite.plugin.spi.TransformContext;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Existing Paper 1.20.1 compatibility pipeline for the Fabric runtime. */
public final class LegacyPluginRemapping implements PluginRemapping {
    @Override
    public boolean requiresInternalAccess(String pluginId, Path plugin, List<Path> libraries) throws IOException {
        return InternalAccessDetector.requiresRemapping(pluginId, plugin, libraries);
    }

    @Override
    public void prepareLibrary(Path source, TransformContext context) throws IOException {
        InternalAccessDetector.indexLibrary(context.pluginId(), source);
    }

    @Override
    public byte[] apply(byte[] bytes, TransformContext context) {
        return new LegacyNameTransform().apply(new EntityAbiTransform().apply(
                new LegacyTextConstructorTransform().apply(bytes, context), context), context);
    }
}
