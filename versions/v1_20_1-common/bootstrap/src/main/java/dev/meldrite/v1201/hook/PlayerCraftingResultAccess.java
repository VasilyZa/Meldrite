package dev.meldrite.v1201.hook;

import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.ResultContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(InventoryMenu.class)
public interface PlayerCraftingResultAccess {
    @Accessor("resultSlots") ResultContainer meldrite$getResult();
}
