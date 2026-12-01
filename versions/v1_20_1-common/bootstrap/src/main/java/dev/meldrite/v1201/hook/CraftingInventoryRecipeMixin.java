package dev.meldrite.v1201.hook;

import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.crafting.Recipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Stores the current recipe on the crafting matrix that produced it. */
@Mixin(TransientCraftingContainer.class)
public abstract class CraftingInventoryRecipeMixin {
    @Unique private Recipe<?> meldrite$currentRecipe;

    public Recipe<?> getCurrentRecipe() {
        return meldrite$currentRecipe;
    }

    public void setCurrentRecipe(Recipe<?> recipe) {
        meldrite$currentRecipe = recipe;
    }
}
