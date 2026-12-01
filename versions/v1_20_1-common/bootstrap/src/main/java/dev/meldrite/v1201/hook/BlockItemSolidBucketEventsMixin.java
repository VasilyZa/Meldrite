package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeBucketEvents;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BlockItem.class)
public abstract class BlockItemSolidBucketEventsMixin {
    @WrapOperation(method = "place", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/BlockItem;placeBlock(Lnet/minecraft/world/item/context/BlockPlaceContext;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 1, allow = 1)
    private boolean meldrite$solidBucketPlacement(BlockItem item, BlockPlaceContext context, BlockState state,
            Operation<Boolean> original) {
        if (item instanceof SolidBucketItem && !NativeBucketEvents.empty(context.getPlayer(), context.getLevel(),
                context.getClickedPos())) return false;
        return original.call(item, context, state);
    }
}
