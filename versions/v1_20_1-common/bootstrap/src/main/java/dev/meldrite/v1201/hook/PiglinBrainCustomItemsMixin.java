package dev.meldrite.v1201.hook;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePiglinItems;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
@Mixin(PiglinAi.class)
public abstract class PiglinBrainCustomItemsMixin {
    @WrapOperation(method = {"pickUpItem", "stopHoldingOffHandItem", "wantsToPickup", "isNotHoldingLovedItemInOffHand"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/piglin/PiglinAi;isLovedItem(Lnet/minecraft/world/item/ItemStack;)Z"))
    private static boolean meldrite$customInterest(ItemStack stack, Operation<Boolean> original, Piglin piglin) { var state = (NativePiglinItems) piglin; return original.call(stack) || state.meldrite$interestItems().contains(stack.getItem()) || state.meldrite$barterItems().contains(stack.getItem()); }
}
