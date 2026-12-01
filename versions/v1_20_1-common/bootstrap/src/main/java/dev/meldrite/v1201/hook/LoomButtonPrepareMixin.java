package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.InventoryEventBridge;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.LoomMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LoomMenu.class)
public abstract class LoomButtonPrepareMixin {
    @Inject(method = "clickMenuButton", at = @At("RETURN"))
    private void meldrite$prepare(Player player, int button, CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValue()) InventoryEventBridge.prepareResult(player, (LoomMenu) (Object) this, 3);
    }
}
