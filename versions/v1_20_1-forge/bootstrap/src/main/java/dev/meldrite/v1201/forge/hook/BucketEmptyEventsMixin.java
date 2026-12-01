package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.compat.NativeBucketEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Runs before Forge fluid vaporization as well as the vanilla placement branches. */
@Mixin(BucketItem.class)
public abstract class BucketEmptyEventsMixin {
    @Inject(method = "emptyContents(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/phys/BlockHitResult;Lnet/minecraft/world/item/ItemStack;)Z",
            remap = false, at = @At(value = "INVOKE", target = "Ljava/util/Optional;isPresent()Z", remap = false),
            cancellable = true, require = 1, allow = 1)
    private void meldrite$bucketEmpty(Player player, Level world, BlockPos pos, BlockHitResult hit, ItemStack stack,
            CallbackInfoReturnable<Boolean> callback) {
        if (!NativeBucketEvents.empty(player, world, pos)) callback.setReturnValue(false);
    }
}
