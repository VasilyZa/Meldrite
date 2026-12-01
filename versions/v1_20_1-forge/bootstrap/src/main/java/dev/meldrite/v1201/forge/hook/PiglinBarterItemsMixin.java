package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativePiglinItems;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinAi;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Adds Bukkit currencies to Forge's item-defined currency predicate. */
@Mixin(PiglinAi.class)
public abstract class PiglinBarterItemsMixin {
    @WrapOperation(method = {"stopHoldingOffHandItem", "wantsToPickup", "canAdmire"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/ItemStack;isPiglinCurrency()Z", remap = false), require = 1)
    private static boolean meldrite$customPayment(ItemStack stack, Operation<Boolean> original, Piglin piglin) {
        return original.call(stack) || ((NativePiglinItems) piglin).meldrite$barterItems().contains(stack.getItem());
    }

    @Mixin(Piglin.class)
    public abstract static class Hold {
        @WrapOperation(method = "holdInOffHand", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/item/ItemStack;isPiglinCurrency()Z", remap = false), require = 1)
        private boolean meldrite$paymentDrop(ItemStack stack, Operation<Boolean> original) {
            return original.call(stack) || ((NativePiglinItems) this).meldrite$barterItems().contains(stack.getItem());
        }
    }
}
