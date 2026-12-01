package dev.meldrite.v1201.hook;

import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CraftingMenu.class)
public interface CraftingScreenHandlerAccess {
    @Accessor("craftSlots") CraftingContainer meldrite$getInput();
    @Accessor("resultSlots") ResultContainer meldrite$getResult();
    @Invoker("slotChangedCraftingGrid") static void meldrite$updateResult(net.minecraft.world.inventory.AbstractContainerMenu handler,
            net.minecraft.world.level.Level world, net.minecraft.world.entity.player.Player player,
            CraftingContainer input, ResultContainer result) { throw new AssertionError("Mixin invoker not applied"); }
}
