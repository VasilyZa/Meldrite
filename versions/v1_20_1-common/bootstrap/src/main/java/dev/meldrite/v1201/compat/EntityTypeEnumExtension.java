package dev.meldrite.v1201.compat;

import static dev.meldrite.v1201.compat.NativeEnumExtension.field;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;

final class EntityTypeEnumExtension {
    private static final MethodHandle CONSTRUCTOR = constructor();

    private EntityTypeEnumExtension() { }

    static EntityType create(String name, int ordinal, NamespacedKey key, boolean living, boolean spawnable) {
        Class<? extends Entity> entityClass = living ? LivingEntity.class : Entity.class;
        try {
            // The API constructor accepts a minecraft path. Install the full key before publication.
            EntityType type = (EntityType) CONSTRUCTOR.invoke(name, ordinal, key.getKey(), entityClass, -1, spawnable);
            field(EntityType.class, "name").set(type, key.toString());
            field(EntityType.class, "key").set(type, key);
            return type;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native EntityType " + key, failure);
        }
    }

    @SuppressWarnings("unchecked")
    static void publish(List<EntityType> additions) {
        if (additions.isEmpty()) return;
        try {
            Map<String, EntityType> names = (Map<String, EntityType>) field(EntityType.class, "NAME_MAP").get(null);
            for (EntityType type : additions) {
                if (names.containsKey(type.getName().toLowerCase(Locale.ROOT))) {
                    throw new IllegalStateException("Duplicate native EntityType name " + type.getName());
                }
            }
            NativeEnumExtension.publish(EntityType.class, additions);
            for (EntityType type : additions) names.put(type.getName().toLowerCase(Locale.ROOT), type);
            // Native runtime IDs are unrelated to Bukkit's legacy short IDs. Keep ID_MAP intact.
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not publish the native EntityType enum", failure);
        }
    }

    private static MethodHandle constructor() {
        try {
            return MethodHandles.privateLookupIn(EntityType.class, MethodHandles.lookup()).findConstructor(EntityType.class,
                    MethodType.methodType(void.class, String.class, int.class, String.class, Class.class, int.class, boolean.class));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unsupported Paper EntityType constructor", failure);
        }
    }
}
