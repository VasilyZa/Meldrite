package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeFurnaceEvents;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forge's instance method keeps Recipe.assemble and its native result-count handling. */
@Mixin(AbstractFurnaceBlockEntity.class)
public abstract class FurnaceSmeltEventsMixin {
    @WrapOperation(method = "canBurn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/item/crafting/Recipe;assemble(Lnet/minecraft/world/Container;Lnet/minecraft/core/RegistryAccess;)Lnet/minecraft/world/item/ItemStack;"),
            require = 1, allow = 1)
    private ItemStack meldrite$observeResult(Recipe<Container> recipe, Container input, RegistryAccess registries,
            Operation<ItemStack> original) {
        return NativeFurnaceEvents.observeResult(recipe, original.call(recipe, input, registries));
    }

    @Inject(method = "burn", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/core/NonNullList;get(I)Ljava/lang/Object;", ordinal = 1),
            cancellable = true, require = 1, allow = 1)
    private void meldrite$smelt(RegistryAccess registries, Recipe<?> recipe, NonNullList<ItemStack> items,
            int capacity, CallbackInfoReturnable<Boolean> callback, @Local(ordinal = 1) LocalRef<ItemStack> result) {
        ItemStack selected = NativeFurnaceEvents.smelt(recipe, result.get(), capacity);
        if (selected == null) callback.setReturnValue(false); else result.set(selected);
    }
}
