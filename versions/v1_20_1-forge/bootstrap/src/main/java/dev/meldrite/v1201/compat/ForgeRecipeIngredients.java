package dev.meldrite.v1201.compat;

import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.crafting.CompoundIngredient;
import net.minecraftforge.common.crafting.StrictNBTIngredient;

/** Uses Forge's ingredient predicates and serializers for exact recipe choices. */
public final class ForgeRecipeIngredients implements NativeRecipeIngredients.Backend {
    @Override
    public Ingredient exact(List<ItemStack> choices) {
        if (choices.isEmpty()) return Ingredient.EMPTY;
        return CompoundIngredient.of(choices.stream()
                .map(stack -> StrictNBTIngredient.of(stack.copy()))
                .toArray(Ingredient[]::new));
    }

    @Override
    public boolean requiresTesting(Ingredient ingredient) {
        return !ingredient.isSimple();
    }
}
