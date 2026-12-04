package dev.meldrite.v1201.compat;

import dev.meldrite.paper.compat.LegacyMappings;
import java.util.function.Supplier;
import org.objectweb.asm.tree.ClassNode;

import static dev.meldrite.v1201.compat.NativeLegacyNmsApiTransform.addStaticForwarder;

/** Applies the shared API transforms for the declared 1.20.1 Mixin anchors. */
public final class NativeMixinPluginSupport {
    private static final String BREWING = "dev/meldrite/v1201/compat/NativeBrewing";

    private NativeMixinPluginSupport() { }

    public static void preApply(ClassNode target, String mixinClassName,
                                Supplier<? extends LegacyMappings.RuntimeNamespace> runtime) {
        String mixin = mixinClassName.substring(mixinClassName.lastIndexOf('.') + 1);
        switch (mixin) {
            case "PlayerListOrderApiMixin" -> NativePlayerListApiTransform.apply(target);
            case "NativeMaterialMixin" -> NativeMaterialApiTransform.apply(target);
            case "NativeEntityTypeMixin", "NativeAttributeMixin", "NativeVillagerProfessionMixin",
                    "NativeBiomeMixin", "NativeEnchantmentTargetMixin", "NativeItemRarityMixin",
                    "NativeCreativeCategoryMixin", "NativeEntityTypeRegistryMixin" -> NativeRegistryApiTransform.apply(target);
            case "BrewingCustomRecipesMixin" -> addBrewingMembers(target, runtime.get());
            default -> NativeLegacyNmsApiTransform.apply(target, mixinClassName, runtime);
        }
    }

    private static void addBrewingMembers(ClassNode target, LegacyMappings.RuntimeNamespace runtime) {
        String stackPredicate = "(L" + runtime.className("net/minecraft/class_1799") + ";)Z";
        addStaticForwarder(target, "isCustomIngredient", stackPredicate, BREWING, "ingredient");
        addStaticForwarder(target, "isCustomInput", stackPredicate, BREWING, "input");
        addStaticForwarder(target, "addPotionMix", "(Lio/papermc/paper/potion/PotionMix;)V", BREWING, "add");
        addStaticForwarder(target, "removePotionMix", "(Lorg/bukkit/NamespacedKey;)Z", BREWING, "remove");
        addStaticForwarder(target, "reload", "()V", BREWING, "reset");
    }
}
