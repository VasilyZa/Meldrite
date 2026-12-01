package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeIgnitionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.context.UseOnContext;
import org.bukkit.event.block.BlockIgniteEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FireChargeItem.class)
public abstract class FireChargeIgnitionEventsMixin {
    @Inject(method = "useOn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/FireChargeItem;playSound(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"),
            cancellable = true, require = 2)
    private void meldrite$ignite(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback,
            @Local BlockPos target) {
        var result = NativeIgnitionEvents.itemUse(context, target, BlockIgniteEvent.IgniteCause.FIREBALL);
        if (result.allowed()) return;
        var player = context.getPlayer();
        if (result.unchangedItem() && (player == null || !player.getAbilities().instabuild)) {
            context.getItemInHand().shrink(1);
        }
        callback.setReturnValue(InteractionResult.PASS);
    }
}
