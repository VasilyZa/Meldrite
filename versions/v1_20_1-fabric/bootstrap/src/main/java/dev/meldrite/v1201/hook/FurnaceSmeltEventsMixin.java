package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeFurnaceEvents;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceSmeltEventsMixin {
    @WrapOperation(method = "canBurn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/crafting/Recipe;getResultItem(Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1, allow = 1)
    private static ItemStack meldrite$observeResult(Recipe<?> recipe, RegistryAccess registries,
            Operation<ItemStack> original) {
        return NativeFurnaceEvents.observeResult(recipe, original.call(recipe, registries));
    }

    @Inject(method = "burn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/core/NonNullList;get(I)Ljava/lang/Object;", ordinal = 1),
            cancellable = true, require = 1, allow = 1)
    private static void meldrite$smelt(RegistryAccess registries, Recipe<?> recipe, NonNullList<ItemStack> items,
            int capacity, CallbackInfoReturnable<Boolean> callback, @Local(ordinal = 1) LocalRef<ItemStack> result,
            @Share("meldrite$selectedSmelt") LocalBooleanRef changed) {
        ItemStack selected = NativeFurnaceEvents.smelt(recipe, result.get(), capacity);
        if (selected == null) {
            callback.setReturnValue(false);
        } else {
            changed.set(selected != result.get());
            result.set(selected);
        }
    }

    // Vanilla grows by one. A plugin may select a multi-item result for this smelt.
    @WrapOperation(method = "burn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/ItemStack;grow(I)V"), require = 1, allow = 1)
    private static void meldrite$resultCount(ItemStack output, int count, Operation<Void> original,
            @Local(ordinal = 1) ItemStack result, @Share("meldrite$selectedSmelt") LocalBooleanRef changed) {
        original.call(output, changed.get() ? result.getCount() : count);
    }
}
