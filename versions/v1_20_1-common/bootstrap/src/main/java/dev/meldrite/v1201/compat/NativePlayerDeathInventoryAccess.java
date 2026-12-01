package dev.meldrite.v1201.compat;

import java.util.List;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

/** The ordered native lists used by Inventory.dropAll and its indexed accessors. */
public interface NativePlayerDeathInventoryAccess {
    List<NonNullList<ItemStack>> meldrite$playerDeathCompartments();
}
