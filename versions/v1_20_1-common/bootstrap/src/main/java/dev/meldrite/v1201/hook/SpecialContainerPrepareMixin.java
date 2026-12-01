package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.InventoryEventBridge;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CartographyTableMenu;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.inventory.LoomMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({CartographyTableMenu.class, GrindstoneMenu.class, LoomMenu.class})
public abstract class SpecialContainerPrepareMixin {
    @Inject(method = "slotsChanged", at = @At("RETURN"))
    private void meldrite$prepare(Container inventory, CallbackInfo ci) {
        var handler = (AbstractContainerMenu) (Object) this;
        InventoryEventBridge.prepareResult(handler, handler instanceof LoomMenu ? 3 : 2);
    }
}
