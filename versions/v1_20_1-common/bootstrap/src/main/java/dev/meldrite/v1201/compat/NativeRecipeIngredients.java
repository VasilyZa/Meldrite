package dev.meldrite.v1201.compat;

import java.util.List;
import java.util.Objects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

/** Custom ingredient implementations must preserve the active Loader's matching semantics. */
public final class NativeRecipeIngredients {
    public interface Backend {
        Ingredient exact(List<ItemStack> choices);
        boolean requiresTesting(Ingredient ingredient);
    }

    private static volatile Backend backend;

    private NativeRecipeIngredients() { }

    public static void bind(Backend implementation) {
        backend = Objects.requireNonNull(implementation, "implementation");
    }

    public static Ingredient exact(List<ItemStack> choices) { return backend().exact(choices); }
    public static boolean requiresTesting(Ingredient ingredient) { return backend().requiresTesting(ingredient); }

    private static Backend backend() {
        var current = backend;
        if (current == null) throw new IllegalStateException("Native recipe ingredients have not been bound");
        return current;
    }
}
