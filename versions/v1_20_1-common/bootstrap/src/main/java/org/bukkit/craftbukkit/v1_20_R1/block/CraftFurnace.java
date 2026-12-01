package org.bukkit.craftbukkit.v1_20_R1.block;

import dev.meldrite.v1201.compat.NativeFurnaceCookSpeedAccess;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Furnace;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryFurnace;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftCookingRecipe;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventory;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftNamespacedKey;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.FurnaceInventory;

public class CraftFurnace extends CraftContainer implements Furnace {
    public CraftFurnace(ServerLevel world, BlockPos position, BlockState state,
                        AbstractFurnaceBlockEntity furnace, boolean useSnapshot) {
        super(world, position, state, furnace, useSnapshot);
    }

    protected AbstractFurnaceBlockEntity furnace() { return (AbstractFurnaceBlockEntity) snapshot; }
    @Override public AbstractFurnaceBlockEntity getTileEntity() { return (AbstractFurnaceBlockEntity) tileEntity; }
    @Override public AbstractFurnaceBlockEntity getSnapshot() { return furnace(); }

    @Override public FurnaceInventory getInventory() {
        CraftInventory inventory = (CraftInventory) super.getInventory();
        return new CraftInventoryFurnace(inventory.getInventory(), this);
    }

    @Override public FurnaceInventory getSnapshotInventory() {
        return new CraftInventoryFurnace(snapshot, this);
    }

    @Override public short getBurnTime() { return (short) furnace().litTime; }
    @Override public void setBurnTime(short burnTime) {
        furnace().litTime = burnTime;
        state = state.setValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT, burnTime > 0);
    }
    @Override public short getCookTime() { return (short) furnace().cookingProgress; }
    @Override public void setCookTime(short cookTime) { furnace().cookingProgress = cookTime; }
    @Override public int getCookTimeTotal() { return furnace().cookingTotalTime; }
    @Override public void setCookTimeTotal(int cookTimeTotal) {
        furnace().cookingTotalTime = cookTimeTotal;
    }

    @Override public double getCookSpeedMultiplier() {
        return ((NativeFurnaceCookSpeedAccess) furnace()).meldrite$getCookSpeedMultiplier();
    }

    @Override public void setCookSpeedMultiplier(double multiplier) {
        if (!Double.isFinite(multiplier) || multiplier < 0.0D || multiplier > 200.0D) {
            throw new IllegalArgumentException("cookSpeedMultiplier must be between 0 and 200");
        }
        ((NativeFurnaceCookSpeedAccess) furnace()).meldrite$setCookSpeedMultiplier(multiplier);
        furnace().cookingTotalTime = AbstractFurnaceBlockEntity.getTotalCookTime(world, furnace());
    }

    @Override public Map<CookingRecipe<?>, Integer> getRecipesUsed() {
        Map<CookingRecipe<?>, Integer> result = new HashMap<>();
        furnace().recipesUsed.forEach((key, count) -> world.getRecipeManager().byKey(key).ifPresent(recipe -> {
            if (recipe instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe cookingRecipe) {
                result.put(CraftCookingRecipe.fromMinecraft(cookingRecipe, world.registryAccess()), count);
            }
        }));
        return Map.copyOf(result);
    }

    @Override public int getRecipeUsedCount(NamespacedKey recipe) {
        Objects.requireNonNull(recipe, "recipe");
        return furnace().recipesUsed.getInt(CraftNamespacedKey.toMinecraft(recipe));
    }

    @Override public boolean hasRecipeUsedCount(NamespacedKey recipe) {
        Objects.requireNonNull(recipe, "recipe");
        return furnace().recipesUsed.containsKey(CraftNamespacedKey.toMinecraft(recipe));
    }

    @Override public void setRecipeUsedCount(CookingRecipe<?> recipe, int count) {
        Objects.requireNonNull(recipe, "recipe");
        var key = CraftNamespacedKey.toMinecraft(recipe.getKey());
        var nativeRecipe = world.getRecipeManager().byKey(key);
        if (nativeRecipe.isEmpty() || !(nativeRecipe.get() instanceof net.minecraft.world.item.crafting.AbstractCookingRecipe)) {
            throw new IllegalArgumentException(recipe.getKey() + " is not a registered cooking recipe");
        }
        if (count <= 0) furnace().recipesUsed.removeInt(key);
        else furnace().recipesUsed.put(key, count);
    }

    @Override public void setRecipesUsed(Map<CookingRecipe<?>, Integer> recipesUsed) {
        Objects.requireNonNull(recipesUsed, "recipesUsed");
        furnace().recipesUsed.clear();
        recipesUsed.forEach((recipe, count) -> {
            Objects.requireNonNull(recipe, "recipe");
            if (count != null) setRecipeUsedCount(recipe, count);
        });
    }
}
