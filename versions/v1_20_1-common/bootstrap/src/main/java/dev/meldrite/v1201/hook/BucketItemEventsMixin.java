package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeBucketEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BucketItem.class)
public abstract class BucketItemEventsMixin {
    @WrapMethod(method = "use")
    private InteractionResultHolder<ItemStack> meldrite$bucketUse(Level world, Player player, InteractionHand hand,
            Operation<InteractionResultHolder<ItemStack>> original) {
        try (var scope = NativeBucketEvents.begin(world, player, hand)) {
            if (scope != null && !scope.entered()) return InteractionResultHolder.fail(player.getItemInHand(hand));
            return original.call(world, player, hand);
        }
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/BucketItem;getPlayerPOVHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/level/ClipContext$Fluid;)Lnet/minecraft/world/phys/BlockHitResult;"),
            require = 1, allow = 1)
    private BlockHitResult meldrite$bucketHit(Level world, Player player, ClipContext.Fluid mode,
            Operation<BlockHitResult> original) {
        BlockHitResult hit = original.call(world, player, mode);
        NativeBucketEvents.hit(world, player, hit);
        return hit;
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1, allow = 1)
    private ItemStack meldrite$bucketFill(BucketPickup pickup, LevelAccessor world, BlockPos pos, BlockState state,
            Operation<ItemStack> original) {
        return NativeBucketEvents.pickup(pickup, world, pos, state, original);
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ItemUtils;createFilledResult(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1, allow = 1)
    private ItemStack meldrite$filledResult(ItemStack held, Player player, ItemStack result,
            Operation<ItemStack> original) {
        return original.call(held, player, NativeBucketEvents.fillResult(held, player, result));
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/BucketItem;getEmptySuccessItem(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1, allow = 1)
    private ItemStack meldrite$bucketResult(ItemStack held, Player player, Operation<ItemStack> original) {
        return NativeBucketEvents.emptyResult(held, player, original.call(held, player));
    }
}
