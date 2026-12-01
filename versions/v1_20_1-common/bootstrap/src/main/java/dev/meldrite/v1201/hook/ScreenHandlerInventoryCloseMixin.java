package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.InventoryEventBridge;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public abstract class ScreenHandlerInventoryCloseMixin {
    @Inject(method = "removed", at = @At("HEAD"))
    private void meldrite$dispatchInventoryClose(Player player, CallbackInfo callback) {
        InventoryEventBridge.fireCloseEvent(player, (AbstractContainerMenu) (Object) this);
    }
}
