package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.world.Container;
import org.bukkit.inventory.InventoryHolder;

public class CraftSaddledInventory extends CraftInventoryAbstractHorse implements org.bukkit.inventory.SaddledHorseInventory {
    public CraftSaddledInventory(Container inventory) { super(inventory); }
    public CraftSaddledInventory(Container inventory, InventoryHolder holder) { super(inventory, holder); }
}
