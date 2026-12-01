package dev.meldrite.v1201.hook;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies CraftBukkit's exact item/NBT choice flag to the native ingredient predicate. */
@Mixin(Ingredient.class)
public abstract class IngredientExactMatchMixin {
    @Shadow public abstract boolean isEmpty();
    @Shadow public abstract ItemStack[] getItems();

    public boolean exact;

    @Inject(method = "test(Lnet/minecraft/world/item/ItemStack;)Z", at = @At("HEAD"), cancellable = true)
    private void meldrite$exactChoice(ItemStack stack, CallbackInfoReturnable<Boolean> callback) {
        if (!exact) return;
        if (stack == null) {
            callback.setReturnValue(false);
            return;
        }
        if (isEmpty()) return; // Preserve the native empty-ingredient contract.
        for (ItemStack choice : getItems()) {
            if (ItemStack.isSameItemSameTags(choice, stack)) {
                callback.setReturnValue(true);
                return;
            }
        }
        callback.setReturnValue(false);
    }
}
