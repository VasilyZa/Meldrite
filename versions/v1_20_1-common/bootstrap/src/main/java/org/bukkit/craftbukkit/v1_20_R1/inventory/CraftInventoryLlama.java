package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.world.Container;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public class CraftInventoryLlama extends CraftInventoryAbstractHorse implements org.bukkit.inventory.LlamaInventory {
    public CraftInventoryLlama(Container inventory) { super(inventory); }
    public CraftInventoryLlama(Container inventory, InventoryHolder holder) { super(inventory, holder); }
    @Override public ItemStack getDecor() { return getItem(1); }
    @Override public void setDecor(ItemStack stack) { setItem(1, stack); }
}
