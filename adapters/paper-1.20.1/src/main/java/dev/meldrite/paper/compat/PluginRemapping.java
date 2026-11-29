package dev.meldrite.paper.compat;

import dev.meldrite.plugin.spi.ClassTransform;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** The native target supplies classification, indexing and bytecode mapping together. */
public interface PluginRemapping extends ClassTransform {
    boolean requiresInternalAccess(String pluginId, Path plugin, List<Path> libraries) throws IOException;
}
