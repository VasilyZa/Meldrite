package dev.meldrite.v1201.compat;

import java.util.List;
import net.fabricmc.fabric.api.recipe.v1.ingredient.DefaultCustomIngredients;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;

public final class FabricRecipeIngredients implements NativeRecipeIngredients.Backend {
    @Override
    public Ingredient exact(List<ItemStack> choices) {
        return DefaultCustomIngredients.any(choices.stream()
                .map(stack -> DefaultCustomIngredients.nbt(stack, true)).toArray(Ingredient[]::new));
    }

    @Override
    public boolean requiresTesting(Ingredient ingredient) { return ingredient.requiresTesting(); }
}
