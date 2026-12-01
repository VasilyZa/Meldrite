package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeBucketEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BucketItem.class)
public abstract class BucketEmptyEventsMixin {
    @Inject(method = "emptyContents", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;dimensionType()Lnet/minecraft/world/level/dimension/DimensionType;"),
            cancellable = true, require = 1, allow = 1)
    private void meldrite$bucketEmpty(Player player, Level world, BlockPos pos, BlockHitResult hit,
            CallbackInfoReturnable<Boolean> callback) {
        if (!NativeBucketEvents.empty(player, world, pos)) callback.setReturnValue(false);
    }
}
