package org.bukkit.craftbukkit.v1_20_R1.inventory;

import dev.meldrite.v1201.compat.NativeRecipeIngredients;
import dev.meldrite.v1201.compat.NativeRecipes;
import java.util.Arrays;
import net.minecraft.world.item.crafting.Ingredient;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;

public interface CraftRecipe extends Recipe {
    default void addToCraftingManager() {
        NativeRecipes.add(NativeRecipes.server().getRecipeManager(), NativeRecipes.toMinecraft(this));
    }

    default Ingredient toNMS(RecipeChoice choice, boolean requireNotEmpty) {
        return toIngredient(choice, requireNotEmpty);
    }

    static Ingredient toIngredient(RecipeChoice choice, boolean requireNotEmpty) {
        Ingredient ingredient;
        if (choice == null) ingredient = Ingredient.EMPTY;
        else if (choice instanceof NativeChoice nativeChoice) ingredient = nativeChoice.ingredient;
        else if (choice instanceof NativeExactChoice nativeChoice) ingredient = nativeChoice.ingredient;
        else if (choice instanceof NativePredicateChoice nativeChoice) ingredient = nativeChoice.ingredient;
        else if (choice instanceof RecipeChoice.MaterialChoice materials) {
            ingredient = Ingredient.of(materials.getChoices().stream()
                    .map(material -> CraftItemStack.asNMSCopy(new org.bukkit.inventory.ItemStack(material))));
        } else if (choice instanceof RecipeChoice.ExactChoice exact) {
            ingredient = NativeRecipeIngredients.exact(exact.getChoices().stream().map(CraftItemStack::asNMSCopy).toList());
        } else throw new IllegalArgumentException("Unknown recipe choice: " + choice.getClass().getName());
        if (requireNotEmpty && !(choice instanceof NativePredicateChoice)
                && Arrays.stream(ingredient.getItems()).noneMatch(stack -> !stack.isEmpty())) {
            throw new IllegalArgumentException("Recipe requires at least one non-air choice");
        }
        return ingredient;
    }

    static RecipeChoice toBukkit(Ingredient ingredient) {
        if (ingredient == Ingredient.EMPTY) return null;
        var items = ingredient.getItems();
        if (NativeRecipeIngredients.requiresTesting(ingredient)) {
            if (Arrays.stream(items).noneMatch(stack -> !stack.isEmpty())) {
                return new NativePredicateChoice(ingredient);
            }
            return new NativeExactChoice(ingredient);
        }
        return items.length == 0 ? null : new NativeChoice(ingredient);
    }

    static net.minecraft.world.item.crafting.CraftingBookCategory getCategory(org.bukkit.inventory.recipe.CraftingBookCategory category) {
        return net.minecraft.world.item.crafting.CraftingBookCategory.valueOf(category.name());
    }
    static org.bukkit.inventory.recipe.CraftingBookCategory getCategory(net.minecraft.world.item.crafting.CraftingBookCategory category) {
        return org.bukkit.inventory.recipe.CraftingBookCategory.valueOf(category.name());
    }
    static net.minecraft.world.item.crafting.CookingBookCategory getCategory(org.bukkit.inventory.recipe.CookingBookCategory category) {
        return net.minecraft.world.item.crafting.CookingBookCategory.valueOf(category.name());
    }
    static org.bukkit.inventory.recipe.CookingBookCategory getCategory(net.minecraft.world.item.crafting.CookingBookCategory category) {
        return org.bukkit.inventory.recipe.CookingBookCategory.valueOf(category.name());
    }

    /** Retains tag and Mod ingredient predicates when a native recipe is inspected and registered again. */
    final class NativeChoice extends RecipeChoice.MaterialChoice {
        private final Ingredient ingredient;
        private NativeChoice(Ingredient ingredient) {
            super(Arrays.stream(ingredient.getItems())
                    .map(stack -> CraftItemStack.asCraftMirror(stack).getType()).distinct().toList());
            this.ingredient = ingredient;
        }
        @Override public boolean test(org.bukkit.inventory.ItemStack item) {
            return ingredient.test(CraftItemStack.asNMSCopy(item));
        }
        @Override public NativeChoice clone() { return new NativeChoice(ingredient); }
    }

    final class NativeExactChoice extends RecipeChoice.ExactChoice {
        private final Ingredient ingredient;
        private NativeExactChoice(Ingredient ingredient) {
            super(Arrays.stream(ingredient.getItems()).map(CraftItemStack::asBukkitCopy).toList());
            this.ingredient = ingredient;
        }
        @Override public boolean test(org.bukkit.inventory.ItemStack item) { return ingredient.test(CraftItemStack.asNMSCopy(item)); }
        @Override public NativeExactChoice clone() { return new NativeExactChoice(ingredient); }
    }

    /** A native predicate can match items without advertising any representative stacks. */
    final class NativePredicateChoice implements RecipeChoice {
        private final Ingredient ingredient;

        private NativePredicateChoice(Ingredient ingredient) {
            this.ingredient = ingredient;
        }

        @Override
        public org.bukkit.inventory.ItemStack getItemStack() {
            for (var item : ingredient.getItems()) {
                if (!item.isEmpty()) return CraftItemStack.asBukkitCopy(item);
            }
            throw new UnsupportedOperationException("NATIVE_RECIPE_CHOICE_REPRESENTATIVE_UNAVAILABLE");
        }

        @Override
        public boolean test(org.bukkit.inventory.ItemStack item) {
            return ingredient.test(CraftItemStack.asNMSCopy(item));
        }

        @Override
        public NativePredicateChoice clone() {
            return new NativePredicateChoice(ingredient);
        }
    }
}
