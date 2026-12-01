package dev.meldrite.v1201.bridge;

import dev.meldrite.foundation.ResourceKey;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.RegistryLayer;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Immutable key inventory sampled from the active native registries.
 * Named scopes use complete registry IDs alongside static, world and reloadable groups.
 */
public final class NativeRegistrySnapshot {
    private final Map<String, Set<ResourceKey>> scopes;
    private final Set<String> staticScopes;
    private final Set<String> reloadableScopes;

    private NativeRegistrySnapshot(Map<String, Set<ResourceKey>> builtIn,
                                   Map<String, Set<ResourceKey>> world,
                                   Map<String, Set<ResourceKey>> reloadable) {
        Map<String, Set<ResourceKey>> combined = new LinkedHashMap<>();
        staticScopes = addGroup(combined, "static", builtIn);
        addGroup(combined, "world", world);
        reloadableScopes = addGroup(combined, "reloadable", reloadable);
        scopes = Map.copyOf(combined);
    }

    /** Call on the server thread after native registry registration has completed. */
    public static NativeRegistrySnapshot capture(MinecraftServer server) {
        Objects.requireNonNull(server, "server");
        if (!server.isSameThread()) throw new IllegalStateException("ASYNC_NATIVE_REGISTRY_CAPTURE");
        return capture(RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY),
                server.registryAccess(), server.registries().getLayer(RegistryLayer.RELOADABLE));
    }

    /**
     * Samples keys through the native Registry API, including loader-provided wrappers.
     * Active registries outside the built-in and RELOADABLE layers have world lifetime.
     */
    public static NativeRegistrySnapshot capture(RegistryAccess builtInAccess, RegistryAccess activeAccess,
                                                 RegistryAccess reloadableAccess) {
        Map<String, Set<ResourceKey>> builtIn = read(Objects.requireNonNull(builtInAccess, "builtInAccess"));
        Map<String, Set<ResourceKey>> active = read(Objects.requireNonNull(activeAccess, "activeAccess"));
        Map<String, Set<ResourceKey>> reloadable = read(Objects.requireNonNull(reloadableAccess, "reloadableAccess"));
        builtIn.forEach((scope, keys) -> {
            if (active.containsKey(scope) && !active.get(scope).equals(keys)) {
                throw new IllegalArgumentException("NATIVE_STATIC_REGISTRY_MISMATCH " + scope);
            }
        });
        reloadable.forEach((scope, keys) -> {
            if (builtIn.containsKey(scope) || !keys.equals(active.get(scope))) {
                throw new IllegalArgumentException("NATIVE_RELOADABLE_REGISTRY_MISMATCH " + scope);
            }
        });
        Map<String, Set<ResourceKey>> world = new LinkedHashMap<>(active);
        builtIn.keySet().forEach(world::remove);
        reloadable.keySet().forEach(world::remove);
        return new NativeRegistrySnapshot(builtIn, world, reloadable);
    }

    public Map<String, Set<ResourceKey>> scopes() { return scopes; }
    public Set<String> staticScopes() { return staticScopes; }
    public Set<String> reloadableScopes() { return reloadableScopes; }

    private static Map<String, Set<ResourceKey>> read(RegistryAccess access) {
        Map<String, Set<ResourceKey>> scopes = new LinkedHashMap<>();
        try (var registries = access.registries()) {
            registries.forEach(entry -> {
                Registry<?> registry = entry.value();
                ResourceLocation registryId = entry.key().location();
                if (!registryId.equals(registry.key().location())) {
                    throw new IllegalArgumentException("NATIVE_REGISTRY_KEY_MISMATCH " + registryId);
                }
                Set<ResourceKey> keys = new LinkedHashSet<>();
                for (ResourceLocation entryId : registry.keySet()) {
                    keys.add(new ResourceKey(registryId.getNamespace(), registryId.getPath(),
                            entryId.getNamespace(), entryId.getPath()));
                }
                if (scopes.putIfAbsent(registryId.toString(), Set.copyOf(keys)) != null) {
                    throw new IllegalArgumentException("DUPLICATE_NATIVE_REGISTRY " + registryId);
                }
            });
        }
        return scopes;
    }

    private static Set<String> addGroup(Map<String, Set<ResourceKey>> target, String name,
                                         Map<String, Set<ResourceKey>> registries) {
        Set<ResourceKey> entries = new LinkedHashSet<>();
        registries.forEach((scope, keys) -> {
            if (target.putIfAbsent(scope, keys) != null) {
                throw new IllegalArgumentException("DUPLICATE_REGISTRY_SCOPE " + scope);
            }
            entries.addAll(keys);
        });
        target.put(name, Set.copyOf(entries));
        Set<String> names = new LinkedHashSet<>(registries.keySet());
        names.add(name);
        return Set.copyOf(names);
    }
}
