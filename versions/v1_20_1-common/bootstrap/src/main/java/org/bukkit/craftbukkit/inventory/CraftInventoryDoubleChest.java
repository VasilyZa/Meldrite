package org.bukkit.craftbukkit.inventory;

import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;

/** Unversioned ABI entry point for the live two-sided inventory wrapper. */
public class CraftInventoryDoubleChest extends org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryDoubleChest {
    public CraftInventoryDoubleChest(CompoundContainer inventory) { super(inventory); }
    public CraftInventoryDoubleChest(Container left, Container right) { super(left, right); }
}
