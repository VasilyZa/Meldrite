package dev.meldrite.v1201.compat;

import static dev.meldrite.v1201.compat.NativeEnumExtension.field;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.material.MaterialData;

/** Publishes genuine constants once, before plugin enum collections and switch tables exist. */
final class MaterialEnumExtension {
    private static final MethodHandle CONSTRUCTOR = constructor();

    private MaterialEnumExtension() { }

    static Material create(String name, int ordinal, int nativeId, int stack, int damage, NamespacedKey key, boolean block) {
        try {
            Material material = (Material) CONSTRUCTOR.invoke(name, ordinal, nativeId, stack, damage, MaterialData.class);
            field(Material.class, "key").set(material, key);
            field(Material.class, "isBlock").setBoolean(material, block);
            return material;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native Material " + key, failure);
        }
    }

    @SuppressWarnings("unchecked")
    static void publish(List<Material> additions) {
        if (additions.isEmpty()) return;
        try {
            Map<String, Material> names = (Map<String, Material>) field(Material.class, "BY_NAME").get(null);
            for (Material material : additions) {
                if (names.containsKey(material.name())) throw new IllegalStateException("Duplicate native Material name " + material.name());
            }
            NativeEnumExtension.publish(Material.class, additions);
            for (Material material : additions) names.put(material.name(), material);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not publish the native Material enum", failure);
        }
    }

    private static MethodHandle constructor() {
        try {
            return MethodHandles.privateLookupIn(Material.class, MethodHandles.lookup()).findConstructor(Material.class,
                    MethodType.methodType(void.class, String.class, int.class, int.class, int.class, int.class, Class.class));
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Unsupported Paper Material constructor", failure);
        }
    }

}
