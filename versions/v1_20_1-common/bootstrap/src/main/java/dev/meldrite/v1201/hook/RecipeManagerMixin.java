package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeRecipeManagerAccess;
import dev.meldrite.v1201.compat.NativeInventoryRecipeAccess;
import dev.meldrite.v1201.compat.NativeRecipes;
import com.mojang.datafixers.util.Pair;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RecipeManager.class)
public abstract class RecipeManagerMixin implements NativeRecipeManagerAccess {
    @Shadow private Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> recipes;
    @Shadow private Map<ResourceLocation, Recipe<?>> byName;
    @Override public Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> meldrite$getRecipes() { return recipes; }
    @Override public void meldrite$setRecipes(Map<RecipeType<?>, Map<ResourceLocation, Recipe<?>>> value) { recipes = value; }
    @Override public Map<ResourceLocation, Recipe<?>> meldrite$getRecipesById() { return byName; }
    @Override public void meldrite$setRecipesById(Map<ResourceLocation, Recipe<?>> value) { byName = value; }
    public void addRecipe(Recipe<?> recipe) { NativeRecipes.add((RecipeManager) (Object) this, recipe); }
    public boolean removeRecipe(ResourceLocation id) { return NativeRecipes.remove((RecipeManager) (Object) this, id); }
    public void clearRecipes() { NativeRecipes.clear((RecipeManager) (Object) this); }
    public Optional<Recipe<?>> byKey(ResourceLocation id) { return Optional.ofNullable(byName.get(id)); }

    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;)Ljava/util/Optional;",
            at = @At("RETURN"), require = 1)
    private <C extends Container, T extends Recipe<C>> void meldrite$setCurrentRecipe(
            RecipeType<T> type, C inventory, Level world, CallbackInfoReturnable<Optional<T>> callback) {
        ((NativeInventoryRecipeAccess) inventory).meldrite$setCurrentRecipe(callback.getReturnValue().orElse(null));
    }

    @Inject(method = "getRecipeFor(Lnet/minecraft/world/item/crafting/RecipeType;Lnet/minecraft/world/Container;Lnet/minecraft/world/level/Level;Lnet/minecraft/resources/ResourceLocation;)Ljava/util/Optional;",
            at = @At("RETURN"), require = 1)
    private <C extends Container, T extends Recipe<C>> void meldrite$setCurrentRecipeForCachedId(
            RecipeType<T> type, C inventory, Level world, ResourceLocation cachedId,
            CallbackInfoReturnable<Optional<Pair<ResourceLocation, T>>> callback) {
        Recipe<?> recipe = callback.getReturnValue().map(Pair::getSecond).orElse(null);
        ((NativeInventoryRecipeAccess) inventory).meldrite$setCurrentRecipe(recipe);
    }
}
