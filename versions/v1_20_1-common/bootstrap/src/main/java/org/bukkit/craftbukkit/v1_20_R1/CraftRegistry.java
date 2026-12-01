package org.bukkit.craftbukkit.v1_20_R1;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;

/** A lazy, identity-preserving view of a live native registry. */
public final class CraftRegistry<B extends Keyed, M> implements org.bukkit.Registry<B> {
    private final Supplier<net.minecraft.core.Registry<M>> handle;
    private final BiFunction<NamespacedKey, M, B> projection;
    private final Map<NamespacedKey, Entry<M, B>> cache = new HashMap<>();
    public CraftRegistry(net.minecraft.core.Registry<M> handle, BiFunction<NamespacedKey, M, B> projection) {
        this(() -> handle, projection);
        Objects.requireNonNull(handle);
    }
    public CraftRegistry(Supplier<net.minecraft.core.Registry<M>> handle, BiFunction<NamespacedKey, M, B> projection) {
        this.handle = Objects.requireNonNull(handle);
        this.projection = Objects.requireNonNull(projection);
    }
    public net.minecraft.core.Registry<M> getHandle() { return Objects.requireNonNull(handle.get(), "native registry"); }
    @Override public B get(NamespacedKey key) { return get(key, getHandle()); }
    private synchronized B get(NamespacedKey key, net.minecraft.core.Registry<M> registry) {
        Objects.requireNonNull(key);
        M nativeValue = registry.getOptional(new ResourceLocation(key.getNamespace(), key.getKey())).orElse(null);
        if (nativeValue == null) {
            cache.remove(key);
            return null;
        }
        Entry<M, B> cached = cache.get(key);
        if (cached != null && cached.nativeValue == nativeValue) return cached.projected;
        B projected = Objects.requireNonNull(projection.apply(key, nativeValue), "registry projection");
        // Bukkit's static constants can reenter this registry while their class initializes.
        Entry<M, B> initialized = cache.get(key);
        if (initialized != null && initialized.nativeValue == nativeValue) return initialized.projected;
        cache.put(key, new Entry<>(nativeValue, projected));
        return projected;
    }
    @Override public Stream<B> stream() {
        var registry = getHandle();
        return registry.keySet().stream().map(id -> get(new NamespacedKey(id.getNamespace(), id.getPath()), registry));
    }
    @Override public Iterator<B> iterator() { return stream().iterator(); }
    private record Entry<M, B>(M nativeValue, B projected) { }
}
