package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.ResultContainer;
import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

public class CraftInventorySmithing extends CraftResultInventory implements org.bukkit.inventory.SmithingInventory {
    private final Location location;
    public CraftInventorySmithing(Location location, Container inventory, ResultContainer result) {
        super(inventory, result, org.bukkit.event.inventory.InventoryType.SMITHING);
        this.location = location;
    }
    @Override public Location getLocation() { return location == null ? null : location.clone(); }
    @Override public ResultContainer getResultInventory() { return (ResultContainer) super.getResultInventory(); }
    @Override public ItemStack getResult() { return craftStack(getResultInventory().getItem(0)); }
    @Override public void setResult(ItemStack item) { getResultInventory().setItem(0, nativeStack(item)); }
    @Override public Recipe getRecipe() {
        var recipe = getResultInventory().getRecipeUsed();
        return recipe == null ? null : dev.meldrite.v1201.compat.NativeRecipes.fromMinecraft(recipe);
    }
}
