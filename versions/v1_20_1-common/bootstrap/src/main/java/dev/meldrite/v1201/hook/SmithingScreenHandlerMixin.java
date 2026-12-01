package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.InventoryEventBridge;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.SmithingMenu;
import net.minecraft.world.item.crafting.SmithingRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SmithingMenu.class)
public abstract class SmithingScreenHandlerMixin {
    @Shadow private SmithingRecipe selectedRecipe;
    @Inject(method = "createResult", at = @At("HEAD"))
    private void meldrite$clearRecipe(CallbackInfo ci) {
        selectedRecipe = null;
        var handler = (SmithingMenu) (Object) this;
        ((ResultContainer) handler.getSlot(handler.getResultSlot()).container).setRecipeUsed(null);
    }
    @Inject(method = "createResult", at = @At("RETURN"))
    private void meldrite$prepare(CallbackInfo ci) {
        var handler = (SmithingMenu) (Object) this;
        InventoryEventBridge.prepareResult(((ForgingScreenHandlerPaperAccessMixin) this).meldrite$getPlayer(), handler, handler.getResultSlot());
    }
}
