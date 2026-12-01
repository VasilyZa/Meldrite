package dev.meldrite.v1201.compat;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.stream.Stream;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.stats.Stat;
import net.minecraft.stats.StatType;
import net.minecraft.stats.Stats;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Statistic;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers;
import org.bukkit.entity.EntityType;

/** Binds Bukkit statistics to native types and custom values before plugins initialize enum collections. */
public final class NativeStatisticProjection {
    private static volatile State state;

    private NativeStatisticProjection() { }

    public static synchronized void bind(Map<Statistic, ResourceLocation> vanillaKeys) {
        if (state != null) {
            requireUnchanged(state);
            return;
        }
        var customAliases = new HashMap<ResourceLocation, Statistic>();
        var typeAliases = new HashMap<ResourceLocation, Statistic>();
        for (var entry : vanillaKeys.entrySet()) {
            var aliases = entry.getKey().getType() == Statistic.Type.UNTYPED ? customAliases : typeAliases;
            if (aliases.put(entry.getValue(), entry.getKey()) != null) {
                throw new IllegalStateException("DUPLICATE_BUKKIT_STATISTIC_ALIAS: " + entry.getValue());
            }
        }
        var bindings = new IdentityHashMap<Statistic, Binding>();
        var types = new IdentityHashMap<StatType<?>, Statistic>();
        var custom = new HashMap<ResourceLocation, Statistic>();
        var nativeTypes = new HashMap<ResourceLocation, StatType<?>>();
        var nativeCustom = new HashMap<ResourceLocation, ResourceLocation>();
        var names = new HashSet<String>();
        for (Statistic statistic : Statistic.values()) names.add(statistic.name());
        var additions = new ArrayList<Statistic>();
        try {
            var constructor = MethodHandles.privateLookupIn(Statistic.class, MethodHandles.lookup())
                    .findConstructor(Statistic.class, MethodType.methodType(void.class, String.class, int.class, Statistic.Type.class));
            for (ResourceLocation key : new TreeSet<>(BuiltInRegistries.STAT_TYPE.keySet())) {
                StatType<?> type = BuiltInRegistries.STAT_TYPE.getOptional(key).orElseThrow();
                nativeTypes.put(key, type);
                if (type == Stats.CUSTOM) continue;
                Statistic.Type apiType = apiType(type);
                if (apiType == null) {
                    // Bukkit has no argument type for other native registry domains. Native counters stay available to Mods.
                    java.util.logging.Logger.getLogger("Meldrite").warning("BUKKIT_STATISTIC_VALUE_DOMAIN_UNREPRESENTABLE: "
                            + key + " -> " + type.getRegistry().key().location());
                    continue;
                }
                Statistic statistic = typeAliases.remove(key);
                if (statistic == null) {
                    String name = NativeEnumExtension.enumName("type:" + key);
                    if (!names.add(name)) throw new IllegalStateException("NATIVE_STATISTIC_ENUM_NAME_COLLISION: " + key);
                    statistic = (Statistic) constructor.invoke(name, Statistic.values().length + additions.size(), apiType);
                    NativeEnumExtension.field(Statistic.class, "key").set(statistic, new NamespacedKey(key.getNamespace(), key.getPath()));
                    additions.add(statistic);
                }
                if (statistic.getType() != apiType) throw new IllegalStateException("BUKKIT_STATISTIC_VALUE_DOMAIN_CHANGED: " + key);
                bindings.put(statistic, new Binding(type, null));
                types.put(type, statistic);
            }
            for (ResourceLocation key : new TreeSet<>(BuiltInRegistries.CUSTOM_STAT.keySet())) {
                ResourceLocation value = BuiltInRegistries.CUSTOM_STAT.getOptional(key).orElseThrow();
                nativeCustom.put(key, value);
                Statistic statistic = customAliases.remove(key);
                if (statistic == null) {
                    String name = NativeEnumExtension.enumName("custom:" + key);
                    if (!names.add(name)) throw new IllegalStateException("NATIVE_STATISTIC_ENUM_NAME_COLLISION: " + key);
                    statistic = (Statistic) constructor.invoke(name, Statistic.values().length + additions.size(), Statistic.Type.UNTYPED);
                    NativeEnumExtension.field(Statistic.class, "key").set(statistic, new NamespacedKey(key.getNamespace(), key.getPath()));
                    additions.add(statistic);
                }
                bindings.put(statistic, new Binding(Stats.CUSTOM, value));
                custom.put(value, statistic);
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native statistic projection", failure);
        }
        if (!customAliases.isEmpty() || !typeAliases.isEmpty()) {
            throw new IllegalStateException("BUKKIT_STATISTIC_HAS_NO_NATIVE_IDENTITY: " + customAliases.keySet() + " " + typeAliases.keySet());
        }
        Map<NamespacedKey, Statistic> registry = registryBindings(additions);
        NativeEnumExtension.publish(Statistic.class, additions);
        state = new State(Collections.unmodifiableMap(bindings), Collections.unmodifiableMap(types), Map.copyOf(custom),
                Map.copyOf(nativeTypes), Map.copyOf(nativeCustom), registry);
    }

    /** The API registry can initialize before native statistics are bound. */
    public static org.bukkit.Registry<Statistic> createRegistry() {
        return new org.bukkit.Registry<>() {
            @Override public Statistic get(NamespacedKey key) {
                return requireState().registry.get(Objects.requireNonNull(key, "key"));
            }
            @Override public Stream<Statistic> stream() { return requireState().registry.values().stream(); }
            @Override public Iterator<Statistic> iterator() { return stream().iterator(); }
        };
    }

    private static Map<NamespacedKey, Statistic> registryBindings(List<Statistic> additions) {
        var registry = new LinkedHashMap<NamespacedKey, Statistic>();
        for (Statistic statistic : Statistic.values()) registry.put(statistic.getKey(), statistic);
        var reserved = new HashSet<>(registry.keySet());
        for (Statistic statistic : additions) reserved.add(statistic.getKey());
        var counts = new HashMap<NamespacedKey, Integer>();
        for (Statistic statistic : additions) counts.merge(statistic.getKey(), 1, Integer::sum);
        for (Statistic statistic : additions) {
            NamespacedKey key = statistic.getKey();
            if (registry.containsKey(key) || counts.get(key) > 1) {
                // Native type and custom registries have separate key spaces. Bukkit exposes one registry.
                String domain = statistic.getType() == Statistic.Type.UNTYPED ? "custom" : "type";
                String path = "statistic/" + domain + "/" + key.getNamespace() + "/" + key.getKey();
                NamespacedKey projected = new NamespacedKey("meldrite", path);
                while (!reserved.add(projected)) {
                    path = "_" + path;
                    projected = new NamespacedKey("meldrite", path);
                }
                try {
                    NativeEnumExtension.field(Statistic.class, "key").set(statistic, projected);
                } catch (ReflectiveOperationException failure) {
                    throw new IllegalStateException("Could not disambiguate native statistic key " + key, failure);
                }
                java.util.logging.Logger.getLogger("Meldrite").warning("BUKKIT_STATISTIC_KEY_DISAMBIGUATED: "
                        + domain + " " + key + " -> " + projected);
                key = projected;
            }
            registry.put(key, statistic);
        }
        return Collections.unmodifiableMap(registry);
    }

    /** Null identifies a native value domain that the locked Bukkit API cannot represent. */
    public static Statistic bukkit(Stat<?> statistic) {
        Objects.requireNonNull(statistic, "statistic");
        State current = requireState();
        return statistic.getType() == Stats.CUSTOM ? current.custom.get(statistic.getValue()) : current.types.get(statistic.getType());
    }

    public static Stat<ResourceLocation> custom(Statistic statistic) {
        Binding binding = binding(statistic);
        if (binding.custom == null) throw new IllegalArgumentException("Statistic requires a material or entity: " + statistic);
        return Stats.CUSTOM.get(binding.custom);
    }

    public static Stat<?> material(Statistic statistic, Material material) {
        if (material == null) throw new IllegalArgumentException("Material cannot be null");
        Binding binding = binding(statistic);
        if (statistic.getType() == Statistic.Type.BLOCK) {
            var block = CraftMagicNumbers.getBlock(material);
            if (block == null) throw new IllegalArgumentException("Material is not a block: " + material);
            return value(binding.type, BuiltInRegistries.BLOCK, block);
        }
        if (statistic.getType() == Statistic.Type.ITEM) {
            var item = CraftMagicNumbers.getItem(material);
            if (item == null) throw new IllegalArgumentException("Material is not an item: " + material);
            return value(binding.type, BuiltInRegistries.ITEM, item);
        }
        throw new IllegalArgumentException("Statistic does not accept a material: " + statistic);
    }

    public static Stat<?> entity(Statistic statistic, EntityType entity) {
        if (entity == null || entity == EntityType.UNKNOWN) throw new IllegalArgumentException("Entity type must have a native identity");
        Binding binding = binding(statistic);
        if (statistic.getType() != Statistic.Type.ENTITY) throw new IllegalArgumentException("Statistic does not accept an entity: " + statistic);
        return value(binding.type, BuiltInRegistries.ENTITY_TYPE, NativeEntityTypeProjection.nativeType(entity));
    }

    @SuppressWarnings("unchecked")
    private static <T> Stat<T> value(StatType<?> type, Registry<T> registry, T value) {
        if (type.getRegistry() != registry) throw new IllegalArgumentException("STATISTIC_VALUE_DOMAIN_MISMATCH: " + type);
        return ((StatType<T>) type).get(value);
    }

    private static Statistic.Type apiType(StatType<?> type) {
        if (type.getRegistry() == BuiltInRegistries.ITEM) return Statistic.Type.ITEM;
        if (type.getRegistry() == BuiltInRegistries.BLOCK) return Statistic.Type.BLOCK;
        if (type.getRegistry() == BuiltInRegistries.ENTITY_TYPE) return Statistic.Type.ENTITY;
        return null;
    }

    private static Binding binding(Statistic statistic) {
        if (statistic == null) throw new IllegalArgumentException("Statistic cannot be null");
        Binding binding = requireState().bindings.get(statistic);
        if (binding == null) throw new IllegalArgumentException("BUKKIT_STATISTIC_HAS_NO_NATIVE_IDENTITY: " + statistic);
        return binding;
    }

    private static State requireState() {
        State current = state;
        if (current == null) throw new IllegalStateException("NATIVE_STATISTICS_NOT_BOUND");
        return current;
    }

    private static void requireUnchanged(State current) {
        if (!current.nativeTypes.keySet().equals(BuiltInRegistries.STAT_TYPE.keySet())
                || !current.nativeCustom.keySet().equals(BuiltInRegistries.CUSTOM_STAT.keySet())) {
            throw new IllegalStateException("NATIVE_STATISTICS_CHANGED_AFTER_PUBLICATION");
        }
        current.nativeTypes.forEach((key, type) -> {
            if (BuiltInRegistries.STAT_TYPE.getOptional(key).orElse(null) != type) {
                throw new IllegalStateException("NATIVE_STATISTIC_TYPE_IDENTITY_CHANGED: " + key);
            }
        });
        current.nativeCustom.forEach((key, value) -> {
            if (!value.equals(BuiltInRegistries.CUSTOM_STAT.getOptional(key).orElse(null))) {
                throw new IllegalStateException("NATIVE_CUSTOM_STATISTIC_IDENTITY_CHANGED: " + key);
            }
        });
    }

    private record Binding(StatType<?> type, ResourceLocation custom) { }

    private record State(Map<Statistic, Binding> bindings, Map<StatType<?>, Statistic> types,
                         Map<ResourceLocation, Statistic> custom, Map<ResourceLocation, StatType<?>> nativeTypes,
                         Map<ResourceLocation, ResourceLocation> nativeCustom, Map<NamespacedKey, Statistic> registry) { }
}
