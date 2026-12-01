package dev.meldrite.v1201.compat;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;

public interface NativeRecipeManagerAccess {
    Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> meldrite$getRecipes();
    void meldrite$setRecipes(Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> recipes);
    Map<ResourceLocation, Recipe<?>> meldrite$getRecipesById();
    void meldrite$setRecipesById(Map<ResourceLocation, Recipe<?>> recipes);
}
