package org.bukkit.craftbukkit.v1_20_R1.inventory;

import java.util.Objects;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;
import org.bukkit.inventory.ComplexRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.recipe.CookingBookCategory;

/** Exposes native cooking metadata while preserving a Mod recipe's original implementation. */
public final class CraftNativeCookingRecipe extends CookingRecipe<CraftNativeCookingRecipe>
        implements CraftRecipe, ComplexRecipe {
    private final AbstractCookingRecipe handle;
    private final Ingredient nativeInput;
    private final ItemStack nativeResult;
    private final float nativeExperience;
    private final int nativeCookingTime;
    private final String nativeGroup;
    private final CookingBookCategory nativeCategory;

    public CraftNativeCookingRecipe(AbstractCookingRecipe recipe, RegistryAccess registries) {
        this(recipe, recipe.getResultItem(registries));
    }

    public CraftNativeCookingRecipe(AbstractCookingRecipe recipe, net.minecraft.world.item.ItemStack result) {
        this(recipe, result, input(recipe));
    }

    CraftNativeCookingRecipe(AbstractCookingRecipe recipe, net.minecraft.world.item.ItemStack result, RecipeChoice input) {
        super(CraftNamespacedKey.fromMinecraft(recipe.getId()),
                CraftItemStack.asBukkitCopy(result),
                input, recipe.getExperience(), recipe.getCookingTime());
        handle = recipe;
        nativeInput = CraftRecipe.toIngredient(getInputChoice(), false);
        nativeResult = getResult();
        nativeExperience = recipe.getExperience();
        nativeCookingTime = recipe.getCookingTime();
        nativeGroup = recipe.getGroup();
        nativeCategory = CraftRecipe.getCategory(recipe.category());
        setGroup(nativeGroup);
        setCategory(nativeCategory);
    }

    private static RecipeChoice input(AbstractCookingRecipe recipe) {
        var ingredients = recipe.getIngredients();
        if (ingredients.size() != 1) {
            throw new UnsupportedOperationException("NATIVE_COOKING_INPUT_SHAPE_UNSUPPORTED " + recipe.getId());
        }
        RecipeChoice choice = CraftCookingRecipe.inputChoice(recipe);
        if (choice == null) {
            throw new UnsupportedOperationException("NATIVE_COOKING_INPUT_PROJECTION_UNSUPPORTED " + recipe.getId());
        }
        return choice;
    }

    public AbstractCookingRecipe getHandle() {
        if (!nativeResult.equals(getResult()) || CraftRecipe.toIngredient(getInputChoice(), false) != nativeInput
                || Float.compare(getExperience(), nativeExperience) != 0 || getCookingTime() != nativeCookingTime
                || !Objects.equals(getGroup(), nativeGroup) || getCategory() != nativeCategory) {
            throw new UnsupportedOperationException("NATIVE_COOKING_RECIPE_RECONSTRUCTION_UNSUPPORTED " + getKey());
        }
        return handle;
    }
}
