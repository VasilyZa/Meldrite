package org.bukkit.craftbukkit.v1_20_R1.tag;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.tags.TagKey;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;

public abstract class CraftTag<N, B extends Keyed> implements org.bukkit.Tag<B> {
    protected final Registry<N> registry;
    protected final TagKey<N> tag;
    public CraftTag(Registry<N> registry, TagKey<N> tag) {
        this.registry = Objects.requireNonNull(registry);
        this.tag = Objects.requireNonNull(tag);
        registry.getTag(tag).orElseThrow(() -> new IllegalArgumentException("Unknown native tag: " + tag.location()));
    }
    public HolderSet.Named<N> getHandle() { return registry.getTag(tag).orElseThrow(); }
    protected abstract N toNative(B value);
    protected abstract B toBukkit(N value);
    @Override public NamespacedKey getKey() { return new NamespacedKey(tag.location().getNamespace(), tag.location().getPath()); }
    @Override public boolean isTagged(B value) {
        N nativeValue = toNative(Objects.requireNonNull(value));
        return nativeValue != null && registry.wrapAsHolder(nativeValue).is(tag);
    }
    @Override public Set<B> getValues() {
        return getHandle().stream().map(entry -> Objects.requireNonNull(toBukkit(entry.value())))
                .collect(Collectors.toUnmodifiableSet());
    }
}
