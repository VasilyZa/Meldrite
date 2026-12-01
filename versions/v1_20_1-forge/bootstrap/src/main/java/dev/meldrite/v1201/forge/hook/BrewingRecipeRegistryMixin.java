package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.compat.NativeBrewing;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.common.brewing.BrewingRecipeRegistry;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Paper mixes take their existing priority, followed by Forge's registered recipes. */
@Mixin(value = BrewingRecipeRegistry.class, remap = false)
public abstract class BrewingRecipeRegistryMixin {
    @Inject(method = "getOutput", at = @At("HEAD"), cancellable = true, require = 1)
    private static void meldrite$customOutput(ItemStack input, ItemStack ingredient,
            CallbackInfoReturnable<ItemStack> callback) {
        // Keep the registry's single-item input and nonempty ingredient requirements.
        if (input.isEmpty() || input.getCount() != 1 || ingredient.isEmpty()) return;
        ItemStack output = NativeBrewing.craft(input, ingredient);
        if (output != null) callback.setReturnValue(output);
    }

    @Inject(method = "isValidInput", at = @At("HEAD"), cancellable = true, require = 1)
    private static void meldrite$customInput(ItemStack input, CallbackInfoReturnable<Boolean> callback) {
        if (!input.isEmpty() && NativeBrewing.input(input)) callback.setReturnValue(true);
    }

    @Inject(method = "isValidIngredient", at = @At("HEAD"), cancellable = true, require = 1)
    private static void meldrite$customIngredient(ItemStack ingredient, CallbackInfoReturnable<Boolean> callback) {
        if (!ingredient.isEmpty() && NativeBrewing.ingredient(ingredient)) callback.setReturnValue(true);
    }
}
