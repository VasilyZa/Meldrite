package org.bukkit.craftbukkit.v1_20_R1.inventory;

import java.util.Objects;
import net.minecraft.world.Container;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;

/** Input slots followed by the native result slots, as exposed by Bukkit. */
public class CraftResultInventory extends CraftInventory {
    private final Container resultInventory;
    public CraftResultInventory(Container inventory, Container resultInventory) {
        super(inventory);
        this.resultInventory = Objects.requireNonNull(resultInventory, "resultInventory");
    }
    protected CraftResultInventory(Container inventory, Container resultInventory, InventoryType type) {
        this(inventory, resultInventory, null, type, type.getDefaultTitle());
    }
    protected CraftResultInventory(Container inventory, Container resultInventory,
            org.bukkit.inventory.InventoryHolder holder, InventoryType type, String title) {
        super(inventory, holder, type, title);
        this.resultInventory = Objects.requireNonNull(resultInventory, "resultInventory");
    }
    public Container getIngredientsInventory() { return inventory; }
    public Container getResultInventory() { return resultInventory; }
    @Override public int getSize() { return inventory.getContainerSize() + resultInventory.getContainerSize(); }
    @Override public ItemStack getItem(int slot) {
        checkIndex(slot);
        return craftStack(slot < inventory.getContainerSize() ? inventory.getItem(slot) : resultInventory.getItem(slot - inventory.getContainerSize()));
    }
    @Override public void setItem(int slot, ItemStack item) {
        checkIndex(slot);
        Container target = slot < inventory.getContainerSize() ? inventory : resultInventory;
        target.setItem(slot < inventory.getContainerSize() ? slot : slot - inventory.getContainerSize(), nativeStack(item));
    }
    @Override public ItemStack[] getContents() {
        ItemStack[] contents = new ItemStack[getSize()];
        for (int i = 0; i < contents.length; i++) contents[i] = getItem(i);
        return contents;
    }
    @Override public void clear() { inventory.clearContent(); inventory.setChanged(); resultInventory.clearContent(); }
}
