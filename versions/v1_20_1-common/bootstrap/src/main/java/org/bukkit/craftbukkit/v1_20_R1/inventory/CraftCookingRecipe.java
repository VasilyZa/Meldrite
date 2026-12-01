package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.RecipeChoice;

public final class CraftCookingRecipe {
    private CraftCookingRecipe() { }

    public static CookingRecipe<?> fromMinecraft(AbstractCookingRecipe nativeRecipe, RegistryAccess registries) {
        CookingRecipe<?> recipe = fromMinecraftIfSupported(nativeRecipe, registries);
        if (recipe == null) {
            throw new UnsupportedOperationException("NATIVE_COOKING_RECIPE_PROJECTION_UNSUPPORTED " + nativeRecipe.getId());
        }
        return recipe;
    }

    /** A null result leaves an unprojectable recipe with its native handle and matching behavior. */
    public static CookingRecipe<?> fromMinecraftIfSupported(AbstractCookingRecipe nativeRecipe, RegistryAccess registries) {
        RecipeChoice choice = inputChoice(nativeRecipe);
        if (choice == null) return null;
        return fromMinecraft(nativeRecipe, nativeRecipe.getResultItem(registries), choice);
    }

    /** Reuses the result that the native furnace has already evaluated. */
    public static CookingRecipe<?> fromMinecraftIfSupported(AbstractCookingRecipe nativeRecipe,
            net.minecraft.world.item.ItemStack evaluatedResult) {
        RecipeChoice choice = inputChoice(nativeRecipe);
        if (choice == null) return null;
        return fromMinecraft(nativeRecipe, evaluatedResult, choice);
    }

    static RecipeChoice inputChoice(AbstractCookingRecipe nativeRecipe) {
        var ingredients = nativeRecipe.getIngredients();
        if (ingredients.size() != 1) return null;
        RecipeChoice choice = CraftRecipe.toBukkit(ingredients.get(0));
        if (choice == null) return null;
        // Vanilla incompleteness also rejects missing tags, while predicate-only inputs need native test().
        if (isVanilla(nativeRecipe) && !(choice instanceof CraftRecipe.NativePredicateChoice) && nativeRecipe.isIncomplete()) {
            return null;
        }
        return choice;
    }

    private static boolean isVanilla(AbstractCookingRecipe nativeRecipe) {
        return nativeRecipe.getClass() == net.minecraft.world.item.crafting.SmeltingRecipe.class
                || nativeRecipe.getClass() == net.minecraft.world.item.crafting.BlastingRecipe.class
                || nativeRecipe.getClass() == net.minecraft.world.item.crafting.SmokingRecipe.class
                || nativeRecipe.getClass() == net.minecraft.world.item.crafting.CampfireCookingRecipe.class;
    }

    private static CookingRecipe<?> fromMinecraft(AbstractCookingRecipe nativeRecipe,
            net.minecraft.world.item.ItemStack evaluatedResult, RecipeChoice choice) {
        if (evaluatedResult.isEmpty()) return null;
        if (!isVanilla(nativeRecipe)) return new CraftNativeCookingRecipe(nativeRecipe, evaluatedResult, choice);
        var key = CraftNamespacedKey.fromMinecraft(nativeRecipe.getId());
        var result = CraftItemStack.asBukkitCopy(evaluatedResult);
        CookingRecipe<?> recipe;
        if (nativeRecipe.getType() == RecipeType.SMELTING) {
            recipe = new CraftFurnaceRecipe(key, result, choice, nativeRecipe.getExperience(), nativeRecipe.getCookingTime());
        } else if (nativeRecipe.getType() == RecipeType.BLASTING) {
            recipe = new CraftBlastingRecipe(key, result, choice, nativeRecipe.getExperience(), nativeRecipe.getCookingTime());
        } else if (nativeRecipe.getType() == RecipeType.SMOKING) {
            recipe = new CraftSmokingRecipe(key, result, choice, nativeRecipe.getExperience(), nativeRecipe.getCookingTime());
        } else if (nativeRecipe.getType() == RecipeType.CAMPFIRE_COOKING) {
            recipe = new CraftCampfireRecipe(key, result, choice, nativeRecipe.getExperience(), nativeRecipe.getCookingTime());
        } else {
            throw new UnsupportedOperationException("Unmapped native cooking recipe type: " + nativeRecipe.getType());
        }
        recipe.setGroup(nativeRecipe.getGroup());
        recipe.setCategory(org.bukkit.inventory.recipe.CookingBookCategory.valueOf(nativeRecipe.category().name()));
        return recipe;
    }

}
