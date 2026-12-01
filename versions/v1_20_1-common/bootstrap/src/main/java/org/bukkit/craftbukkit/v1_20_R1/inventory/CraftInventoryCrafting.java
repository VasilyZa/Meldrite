package org.bukkit.craftbukkit.v1_20_R1.inventory;

import dev.meldrite.v1201.compat.NativeRecipes;
import java.util.Objects;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ResultContainer;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;

public class CraftInventoryCrafting extends CraftInventory implements CraftingInventory {
    private final Container resultInventory;
    public CraftInventoryCrafting(Container matrix, Container result) { this(matrix, result, null); }
    public CraftInventoryCrafting(Container matrix, Container result, InventoryHolder holder) {
        this(matrix, result, holder, matrix.getContainerSize() == 4 ? InventoryType.CRAFTING.getDefaultTitle() : InventoryType.WORKBENCH.getDefaultTitle());
    }
    public CraftInventoryCrafting(Container matrix, Container result, InventoryHolder holder, String title) {
        super(matrix, holder, matrix.getContainerSize() == 4 ? InventoryType.CRAFTING : InventoryType.WORKBENCH, title);
        resultInventory = Objects.requireNonNull(result, "result");
    }
    public Container getMatrixInventory() { return inventory; }
    public Container getResultInventory() { return resultInventory; }
    @Override public int getSize() { return inventory.getContainerSize() + resultInventory.getContainerSize(); }
    @Override public CraftItemStack getItem(int index) {
        if (index < 0 || index >= getSize()) throw new IndexOutOfBoundsException(index);
        return (CraftItemStack) craftStack(index < resultInventory.getContainerSize() ? resultInventory.getItem(index) : inventory.getItem(index - resultInventory.getContainerSize()));
    }
    @Override public void setItem(int index, ItemStack stack) {
        if (index < 0 || index >= getSize()) throw new IndexOutOfBoundsException(index);
        if (index < resultInventory.getContainerSize()) resultInventory.setItem(index, nativeStack(stack));
        else inventory.setItem(index - resultInventory.getContainerSize(), nativeStack(stack));
    }
    @Override public ItemStack[] getContents() {
        var contents = new ItemStack[getSize()];
        for (int i = 0; i < contents.length; i++) contents[i] = getItem(i);
        return contents;
    }
    @Override public ItemStack[] getMatrix() { return mirrorContents(inventory.getContainerSize()); }
    @Override public void setMatrix(ItemStack[] matrix) {
        Objects.requireNonNull(matrix, "matrix");
        if (matrix.length > inventory.getContainerSize()) throw new IllegalArgumentException("Invalid crafting matrix size");
        for (int i = 0; i < inventory.getContainerSize(); i++) inventory.setItem(i, nativeStack(i < matrix.length ? matrix[i] : null));
    }
    public void setContents(ItemStack result, ItemStack[] matrix) { setResult(result); setMatrix(matrix); }
    @Override public ItemStack getResult() { return craftStack(resultInventory.getItem(0)); }
    @Override public void setResult(ItemStack result) { resultInventory.setItem(0, nativeStack(result)); }
    @Override public void clear() { inventory.clearContent(); resultInventory.clearContent(); }
    @Override public Recipe getRecipe() {
        var recipe = resultInventory instanceof ResultContainer result ? result.getRecipeUsed() : null;
        return recipe == null ? null : NativeRecipes.fromMinecraft(recipe);
    }
}
