package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.InventoryEventBridge;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractContainerMenu.class)
public abstract class ScreenHandlerQuickCraftMixin {
    @Inject(method = "clicked", at = @At("HEAD"), cancellable = true)
    private void meldrite$dispatchQuickCraft(int slotIndex, int button, ClickType actionType,
            Player player, CallbackInfo callback) {
        if (actionType != ClickType.QUICK_CRAFT || !(player instanceof ServerPlayer serverPlayer)) return;
        InventoryEventBridge.dispatchQuickCraft((AbstractContainerMenu) (Object) this, slotIndex, button, serverPlayer);
        callback.cancel();
    }
}
