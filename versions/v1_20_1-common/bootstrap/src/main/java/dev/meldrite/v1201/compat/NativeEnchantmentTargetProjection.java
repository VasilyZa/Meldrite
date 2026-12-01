package dev.meldrite.v1201.compat;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.EnchantmentCategory;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftMagicNumbers;
import org.bukkit.enchantments.EnchantmentTarget;

/** Preserves native category predicates for Mod targets and projected item materials. */
public final class NativeEnchantmentTargetProjection {
    private static volatile State state;

    private NativeEnchantmentTargetProjection() { }

    public static synchronized void bind() {
        State current = state;
        if (current != null) {
            for (EnchantmentCategory category : EnchantmentCategory.values()) target(category);
            return;
        }
        EnchantmentTarget[] original = EnchantmentTarget.values();
        var names = new HashSet<String>();
        var aliases = new HashMap<String, EnchantmentTarget>();
        for (EnchantmentTarget target : original) {
            names.add(target.name());
            String name = switch (target.name()) {
                case "TOOL" -> "DIGGER";
                case "ARMOR_TORSO" -> "ARMOR_CHEST";
                default -> target.name();
            };
            // Bukkit ALL is a union and has no corresponding vanilla native category.
            if (target != EnchantmentTarget.ALL) aliases.put(name, target);
            try {
                target.getClass().getDeclaredMethod("meldrite$nativeRegistryProjection");
            } catch (NoSuchMethodException failure) {
                throw new IllegalStateException("EnchantmentTarget was loaded without the native category API transform", failure);
            }
        }
        var targets = new HashMap<EnchantmentCategory, EnchantmentTarget>();
        var categories = new HashMap<EnchantmentTarget, EnchantmentCategory>();
        var additions = new ArrayList<EnchantmentTarget>();
        try {
            // Reuse the existing constant-specific class to retain the API enum's abstract shape.
            Class<?> implementation = EnchantmentTarget.ALL.getClass();
            var constructor = MethodHandles.privateLookupIn(implementation, MethodHandles.lookup())
                    .findConstructor(implementation, MethodType.methodType(void.class, String.class, int.class));
            for (EnchantmentCategory category : EnchantmentCategory.values()) {
                EnchantmentTarget target = aliases.get(category.name());
                if (target == null) {
                    String name = NativeEnumExtension.enumName(category.name());
                    if (!names.add(name)) {
                        throw new IllegalStateException("Native enchantment category enum name collision: " + category.name());
                    }
                    target = (EnchantmentTarget) constructor.invoke(name, original.length + additions.size());
                    additions.add(target);
                }
                targets.put(category, target);
                categories.put(target, category);
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native enchantment targets", failure);
        }
        NativeEnumExtension.publish(EnchantmentTarget.class, additions);
        state = new State(Map.copyOf(targets), Map.copyOf(categories), original.length);
    }

    public static EnchantmentTarget target(EnchantmentCategory category) {
        State current = requireState();
        EnchantmentTarget target = current.targets.get(Objects.requireNonNull(category, "category"));
        if (target == null) {
            throw new IllegalStateException("ENCHANTMENT_TARGET_PUBLICATION_AFTER_PLUGIN_START: " + category.name());
        }
        return target;
    }

    /** Null retains the original API implementation for its existing Material constants and ALL union. */
    public static Boolean includes(EnchantmentTarget target, Material material) {
        State current = state;
        if (current == null || target == EnchantmentTarget.ALL) return null;
        if (target.ordinal() < current.originalCount && !NativeMaterialProjection.extended(material)) return null;
        EnchantmentCategory category = current.categories.get(target);
        if (category == null) throw new IllegalArgumentException("BUKKIT_ENCHANTMENT_TARGET_HAS_NO_NATIVE_CATEGORY: " + target.name());
        Item item = CraftMagicNumbers.getItem(Objects.requireNonNull(material, "material"));
        return item != null && category.canEnchant(item);
    }

    private static State requireState() {
        State current = state;
        if (current == null) throw new IllegalStateException("NATIVE_ENCHANTMENT_TARGETS_NOT_BOUND");
        return current;
    }

    private record State(Map<EnchantmentCategory, EnchantmentTarget> targets,
                         Map<EnchantmentTarget, EnchantmentCategory> categories, int originalCount) { }
}
