package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeIgnitionEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.context.UseOnContext;
import org.bukkit.event.block.BlockIgniteEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FlintAndSteelItem.class)
public abstract class FlintAndSteelIgnitionEventsMixin {
    @Inject(method = "useOn", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/world/level/Level;playSound(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/sounds/SoundEvent;Lnet/minecraft/sounds/SoundSource;FF)V"),
            cancellable = true, require = 1)
    private void meldrite$ignite(UseOnContext context, CallbackInfoReturnable<InteractionResult> callback) {
        BlockPos target = context.getClickedPos().relative(context.getClickedFace());
        var result = NativeIgnitionEvents.itemUse(context, target, BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL);
        if (result.allowed()) return;
        var player = context.getPlayer();
        if (result.unchangedItem() && player != null) {
            context.getItemInHand().hurtAndBreak(1, player, owner -> owner.broadcastBreakEvent(context.getHand()));
        }
        callback.setReturnValue(InteractionResult.PASS);
    }
}
