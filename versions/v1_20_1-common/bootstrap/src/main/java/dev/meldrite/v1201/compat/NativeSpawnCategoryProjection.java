package dev.meldrite.v1201.compat;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.entity.MobCategory;
import org.bukkit.entity.SpawnCategory;

/** Publishes Forge's extensible mob categories before plugin enum collections are initialized. */
public final class NativeSpawnCategoryProjection {
    private static volatile State state;

    private NativeSpawnCategoryProjection() { }

    public static synchronized void bind() {
        if (state != null) {
            for (MobCategory category : MobCategory.values()) category(category);
            return;
        }
        var names = new HashSet<String>();
        for (SpawnCategory category : SpawnCategory.values()) names.add(category.name());
        var categories = new HashMap<MobCategory, SpawnCategory>();
        var nativeCategories = new HashMap<SpawnCategory, MobCategory>();
        var additions = new ArrayList<SpawnCategory>();
        try {
            var constructor = MethodHandles.privateLookupIn(SpawnCategory.class, MethodHandles.lookup())
                    .findConstructor(SpawnCategory.class, MethodType.methodType(void.class, String.class, int.class));
            int ordinal = SpawnCategory.values().length;
            for (MobCategory nativeCategory : MobCategory.values()) {
                SpawnCategory category = vanilla(nativeCategory);
                if (category == null) {
                    String name = NativeEnumExtension.enumName(nativeCategory.name());
                    if (!names.add(name)) throw new IllegalStateException("Native spawn category enum name collision: " + nativeCategory.name());
                    category = (SpawnCategory) constructor.invoke(name, ordinal++);
                    additions.add(category);
                }
                categories.put(nativeCategory, category);
                nativeCategories.put(category, nativeCategory);
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native spawn categories", failure);
        }
        NativeEnumExtension.publish(SpawnCategory.class, additions);
        state = new State(Map.copyOf(categories), Map.copyOf(nativeCategories));
    }

    public static SpawnCategory category(MobCategory category) {
        Objects.requireNonNull(category, "category");
        State current = state;
        SpawnCategory result = current == null ? vanilla(category) : current.categories.get(category);
        if (result == null) throw new IllegalStateException("SPAWN_CATEGORY_PUBLICATION_AFTER_PLUGIN_START: " + category.name());
        return result;
    }

    public static MobCategory category(SpawnCategory category) {
        Objects.requireNonNull(category, "category");
        State current = state;
        if (current != null) {
            MobCategory result = current.nativeCategories.get(category);
            if (result == null) throw new IllegalArgumentException("BUKKIT_SPAWN_CATEGORY_HAS_NO_NATIVE_IDENTITY: " + category.name());
            return result;
        }
        for (MobCategory nativeCategory : MobCategory.values()) {
            if (vanilla(nativeCategory) == category) return nativeCategory;
        }
        throw new IllegalStateException("NATIVE_SPAWN_CATEGORIES_NOT_BOUND: " + category.name());
    }

    private static SpawnCategory vanilla(MobCategory category) {
        return switch (category) {
            case MONSTER -> SpawnCategory.MONSTER;
            case CREATURE -> SpawnCategory.ANIMAL;
            case AMBIENT -> SpawnCategory.AMBIENT;
            case AXOLOTLS -> SpawnCategory.AXOLOTL;
            case WATER_CREATURE -> SpawnCategory.WATER_ANIMAL;
            case WATER_AMBIENT -> SpawnCategory.WATER_AMBIENT;
            case UNDERGROUND_WATER_CREATURE -> SpawnCategory.WATER_UNDERGROUND_CREATURE;
            case MISC -> SpawnCategory.MISC;
            default -> null;
        };
    }

    private record State(Map<MobCategory, SpawnCategory> categories, Map<SpawnCategory, MobCategory> nativeCategories) { }
}
