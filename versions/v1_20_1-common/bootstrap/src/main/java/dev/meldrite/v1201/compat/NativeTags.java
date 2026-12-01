package dev.meldrite.v1201.compat;

import java.util.Objects;
import java.util.function.BiFunction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import org.bukkit.Keyed;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.craftbukkit.v1_20_R1.tag.*;

public final class NativeTags {
    private NativeTags() { }
    private record Binding<N, B extends Keyed>(Registry<N> registry, BiFunction<Registry<N>, TagKey<N>, Tag<B>> projection) {
        Tag<B> get(NamespacedKey key) {
            var nativeKey = TagKey.create(registry.key(), new ResourceLocation(key.getNamespace(), key.getKey()));
            return registry.getTag(nativeKey).isPresent() ? projection.apply(registry, nativeKey) : null;
        }
        Iterable<Tag<B>> all() { return registry.getTagNames().map(key -> projection.apply(registry, key)).toList(); }
    }
    @SuppressWarnings("unchecked")
    private static <T extends Keyed> Binding<?, T> binding(String registry, Class<T> type) {
        Objects.requireNonNull(registry); Objects.requireNonNull(type);
        Binding<?, ?> value = switch (registry) {
            case Tag.REGISTRY_BLOCKS -> { require(type, org.bukkit.Material.class); yield new Binding<>(BuiltInRegistries.BLOCK, CraftBlockTag::new); }
            case Tag.REGISTRY_ITEMS -> { require(type, org.bukkit.Material.class); yield new Binding<>(BuiltInRegistries.ITEM, CraftItemTag::new); }
            case Tag.REGISTRY_FLUIDS -> { require(type, org.bukkit.Fluid.class); yield new Binding<>(BuiltInRegistries.FLUID, CraftFluidTag::new); }
            case Tag.REGISTRY_ENTITY_TYPES -> { require(type, org.bukkit.entity.EntityType.class); yield new Binding<>(BuiltInRegistries.ENTITY_TYPE, CraftEntityTag::new); }
            case Tag.REGISTRY_GAME_EVENTS -> { require(type, org.bukkit.GameEvent.class); yield new Binding<>(BuiltInRegistries.GAME_EVENT, CraftGameEventTag::new); }
            default -> throw new IllegalArgumentException("Unknown tag registry: " + registry);
        };
        return (Binding<?, T>) value;
    }
    private static void require(Class<?> actual, Class<?> expected) {
        if (actual != expected) throw new IllegalArgumentException("Tag registry requires " + expected.getName() + ", got " + actual.getName());
    }
    public static <T extends Keyed> Tag<T> get(String registry, NamespacedKey key, Class<T> type) {
        return binding(registry, type).get(Objects.requireNonNull(key));
    }
    public static <T extends Keyed> Iterable<Tag<T>> all(String registry, Class<T> type) { return binding(registry, type).all(); }
}
