package dev.meldrite.v1201.bootstrap;

import dev.meldrite.paper.compat.LegacyMappings;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;

/** Fabric symbols shared by early native ABI transforms and plugin host binding. */
public final class NativeRuntimeMappings implements LegacyMappings.RuntimeNamespace {
    private static final NativeRuntimeMappings INSTANCE = new NativeRuntimeMappings();
    private final MappingResolver mappings = FabricLoader.getInstance().getMappingResolver();

    private NativeRuntimeMappings() { }

    public static NativeRuntimeMappings current() {
        return INSTANCE;
    }

    @Override
    public String className(String intermediaryName) {
        return mappings.mapClassName("intermediary", intermediaryName.replace('/', '.')).replace('.', '/');
    }

    @Override
    public String intermediaryClassName(String runtimeName) {
        return mappings.unmapClassName("intermediary", runtimeName.replace('/', '.')).replace('.', '/');
    }

    @Override
    public String fieldName(String owner, String name, String descriptor) {
        return mappings.mapFieldName("intermediary", owner.replace('/', '.'), name, descriptor);
    }

    @Override
    public String methodName(String owner, String name, String descriptor) {
        return mappings.mapMethodName("intermediary", owner.replace('/', '.'), name, descriptor);
    }
}
