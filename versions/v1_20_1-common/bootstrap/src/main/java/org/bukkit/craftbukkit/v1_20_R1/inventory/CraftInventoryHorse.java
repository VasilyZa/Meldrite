package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.world.Container;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public class CraftInventoryHorse extends CraftInventoryAbstractHorse implements org.bukkit.inventory.HorseInventory {
    public CraftInventoryHorse(Container inventory) { super(inventory); }
    public CraftInventoryHorse(Container inventory, InventoryHolder holder) { super(inventory, holder); }
    @Override public ItemStack getArmor() { return getItem(1); }
    @Override public void setArmor(ItemStack stack) { setItem(1, stack); }
}
