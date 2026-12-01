package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeBucketEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SolidBucketItem.class)
public abstract class SolidBucketEventsMixin {
    @WrapMethod(method = "useOn", require = 1)
    private InteractionResult meldrite$solidBucket(UseOnContext context, Operation<InteractionResult> original) {
        Player player = context.getPlayer();
        if (player == null) return original.call(context);
        try (var scope = NativeBucketEvents.begin(context.getLevel(), player, context.getHand())) {
            if (scope != null && !scope.entered()) return InteractionResult.FAIL;
            NativeBucketEvents.hit(context.getLevel(), player, new BlockHitResult(context.getClickLocation(),
                    context.getClickedFace(), context.getClickedPos(), context.isInside()));
            return original.call(context);
        }
    }

    @WrapOperation(method = "useOn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/player/Player;setItemInHand(Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 1, allow = 1)
    private void meldrite$emptyBucketResult(Player player, InteractionHand hand, ItemStack nativeResult,
            Operation<Void> original) {
        original.call(player, hand, NativeBucketEvents.emptyResult(player.getItemInHand(hand), player, nativeResult));
    }
}
