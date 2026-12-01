package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeBrewingEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Coordinates Bukkit results between Forge's accepted Pre event and its Post event. */
@Mixin(BrewingStandBlockEntity.class)
public abstract class BrewingStandEventsMixin {
    @WrapOperation(method = "doBrew", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/common/brewing/BrewingRecipeRegistry;brewPotions(Lnet/minecraft/core/NonNullList;Lnet/minecraft/world/item/ItemStack;[I)V"), require = 1)
    private static void meldrite$brew(NonNullList<ItemStack> inputs, ItemStack ingredient, int[] inputSlots,
            Operation<Void> original, Level world, BlockPos position, NonNullList<ItemStack> inventory,
            @Local(ordinal = 0) LocalRef<ItemStack> nativeIngredient,
            @Share("meldrite$brewCancelled") LocalBooleanRef cancelled) {
        if (!NativeBrewingEvents.available(world, position)) {
            original.call(inputs, ingredient, inputSlots);
            return;
        }

        // Compute through the real registry once. Copies retain native item capabilities
        // and keep unaccepted outputs out of the live Bukkit inventory.
        var preview = NonNullList.withSize(inputs.size(), ItemStack.EMPTY);
        ItemStack previewIngredient = ingredient.copy();
        for (int slot = 0; slot < inputs.size(); slot++) {
            ItemStack input = inputs.get(slot);
            preview.set(slot, input == ingredient ? previewIngredient : input.copy());
        }
        ItemStack[] previous = preview.toArray(ItemStack[]::new);
        original.call(preview, previewIngredient, inputSlots);

        // Record recipe changes before listeners edit the live inventory. Serializable
        // capabilities participate in ItemStack.matches even for in-place mutations.
        boolean[] changed = new boolean[inputs.size()];
        for (int slot : inputSlots) {
            if (slot >= 3) {
                changed[slot] = preview.get(slot) != previous[slot]
                        || !ItemStack.matches(inputs.get(slot), preview.get(slot));
            }
        }
        boolean ingredientChanged = !ItemStack.matches(ingredient, previewIngredient);

        if (!NativeBrewingEvents.applyResults(world, position, preview)) {
            cancelled.set(true);
            return;
        }

        for (int slot : inputSlots) {
            // Forge also passes its fuel slot, which a recipe can mutate in place.
            if (slot >= 3 && changed[slot]) {
                inputs.set(slot, preview.get(slot));
            }
        }
        if (ingredientChanged) {
            inputs.set(3, previewIngredient);
            nativeIngredient.set(previewIngredient);
        }
        for (int slot = 0; slot < 3; slot++) {
            inputs.set(slot, preview.get(slot));
        }
    }

    @Inject(method = "doBrew", at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onPotionBrewed(Lnet/minecraft/core/NonNullList;)V"),
            cancellable = true, require = 1)
    private static void meldrite$cancelBrew(Level world, BlockPos position, NonNullList<ItemStack> inventory,
            CallbackInfo callback, @Share("meldrite$brewCancelled") LocalBooleanRef cancelled) {
        if (cancelled.get()) callback.cancel();
    }
}
