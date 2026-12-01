package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.craftbukkit.v1_20_R1.CraftRegistry;
import org.bukkit.entity.EntityType;

/** Frozen registry keys and native identities share one genuine Bukkit enum universe. */
public final class NativeEntityTypeProjection {
    private record Entry(ResourceLocation key, net.minecraft.world.entity.EntityType<?> nativeType, boolean extended) { }
    private record State(Map<EntityType, Entry> entries, Map<ResourceLocation, EntityType> keys,
                         Map<net.minecraft.world.entity.EntityType<?>, EntityType> nativeTypes) { }
    private static volatile State state;

    private NativeEntityTypeProjection() { }

    /** Run after native registrations and attributes settle, before plugins initialize enum collections. */
    public static synchronized void bind() {
        State current = state;
        if (current != null) {
            if (current.nativeTypes.size() != BuiltInRegistries.ENTITY_TYPE.size()) {
                throw new IllegalStateException("Native entity registry changed after EntityType publication");
            }
            for (var nativeType : BuiltInRegistries.ENTITY_TYPE) {
                EntityType type = current.nativeTypes.get(nativeType);
                if (type == null || !current.entries.get(type).key.equals(BuiltInRegistries.ENTITY_TYPE.getKey(nativeType))) {
                    throw new IllegalStateException("Native entity identity changed after EntityType publication");
                }
            }
            return;
        }
        // Class literals and reflection verify the transforms without initializing Registry's server lookups.
        for (Class<?> api : new Class<?>[]{EntityType.class, Registry.class}) {
            try {
                api.getDeclaredMethod("meldrite$nativeRegistryProjection");
            } catch (NoSuchMethodException failure) {
                throw new IllegalStateException(api.getName() + " was loaded without the native EntityType API transform", failure);
            }
        }
        var existing = new HashMap<ResourceLocation, EntityType>();
        var names = new HashSet<String>();
        for (EntityType type : EntityType.values()) {
            names.add(type.name());
            if (type == EntityType.UNKNOWN) continue;
            ResourceLocation key = identifier(type.getKey());
            if (existing.put(key, type) != null) {
                throw new IllegalStateException("Duplicate Bukkit EntityType key " + key);
            }
        }
        var entries = new IdentityHashMap<EntityType, Entry>();
        var nativeTypes = new IdentityHashMap<net.minecraft.world.entity.EntityType<?>, EntityType>();
        var keys = new HashMap<ResourceLocation, EntityType>();
        var additions = new ArrayList<EntityType>();
        int ordinal = EntityType.values().length;
        for (ResourceLocation key : new TreeSet<>(BuiltInRegistries.ENTITY_TYPE.keySet())) {
            var nativeType = BuiltInRegistries.ENTITY_TYPE.getOptional(key)
                    .orElseThrow(() -> new IllegalStateException("Native EntityType disappeared during publication: " + key));
            EntityType type = existing.remove(key);
            boolean extended = type == null;
            if (extended) {
                String name = NativeEnumExtension.enumName(key.toString());
                if (!names.add(name)) throw new IllegalStateException("Native EntityType enum name collision: " + key);
                // DefaultAttributes includes the Loader's registered living suppliers. No factory runs during binding.
                type = EntityTypeEnumExtension.create(name, ordinal++, new NamespacedKey(key.getNamespace(), key.getPath()),
                        DefaultAttributes.hasSupplier(nativeType), nativeType.canSummon());
                additions.add(type);
            }
            if (nativeTypes.put(nativeType, type) != null) {
                throw new IllegalStateException("Native EntityType has multiple registry keys: " + key);
            }
            entries.put(type, new Entry(key, nativeType, extended));
            keys.put(key, type);
        }
        if (!existing.isEmpty()) {
            throw new IllegalStateException("Bukkit EntityTypes have no native registry identity: " + existing.keySet());
        }
        State published = new State(Collections.unmodifiableMap(entries), Map.copyOf(keys), Collections.unmodifiableMap(nativeTypes));
        EntityTypeEnumExtension.publish(additions);
        state = published;
    }

    /** Called from the transformed Registry initializer, after its interface initialization has begun. */
    public static Registry<EntityType> createRegistry() {
        return new CraftRegistry<>(BuiltInRegistries.ENTITY_TYPE, (key, nativeType) -> bukkit(nativeType));
    }

    public static EntityType bukkit(net.minecraft.world.entity.EntityType<?> nativeType) {
        Objects.requireNonNull(nativeType, "nativeType");
        State current = requireState();
        EntityType type = current.nativeTypes.get(nativeType);
        if (type == null) {
            String key = BuiltInRegistries.ENTITY_TYPE.getResourceKey(nativeType)
                    .map(value -> value.location().toString()).orElse("<unregistered>");
            throw new IllegalArgumentException("ENTITY_TYPE_NOT_PROJECTED: " + key);
        }
        requireIdentity(current.entries.get(type));
        return type;
    }

    public static net.minecraft.world.entity.EntityType<?> nativeType(EntityType type) {
        Objects.requireNonNull(type, "type");
        Entry entry = requireState().entries.get(type);
        if (entry == null) throw new IllegalArgumentException("ENTITY_TYPE_HAS_NO_NATIVE_IDENTITY: " + type);
        requireIdentity(entry);
        return entry.nativeType;
    }

    public static boolean extended(EntityType type) {
        State current = state;
        Entry entry = current == null ? null : current.entries.get(type);
        return entry != null && entry.extended;
    }

    /** The fromName contract permits null for unknown names, including unregistered namespaces. */
    public static EntityType match(String name) {
        State current = state;
        if (current == null || name == null) return null;
        ResourceLocation key = ResourceLocation.tryParse(name.toLowerCase(Locale.ROOT));
        return key == null ? null : current.keys.get(key);
    }

    private static State requireState() {
        State current = state;
        if (current == null) throw new IllegalStateException("NATIVE_ENTITY_TYPES_NOT_BOUND: NativeEntityTypeProjection.bind() has not completed");
        return current;
    }

    private static void requireIdentity(Entry entry) {
        if (BuiltInRegistries.ENTITY_TYPE.getOptional(entry.key).orElse(null) != entry.nativeType) {
            throw new IllegalStateException("Native entity identity changed after EntityType publication: " + entry.key);
        }
    }

    private static ResourceLocation identifier(NamespacedKey key) {
        return new ResourceLocation(key.getNamespace(), key.getKey());
    }
}
