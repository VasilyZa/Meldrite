package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeItemDeserialization;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Retains the native factory and exposes rejected plugin reads to their caller. */
@Mixin(ItemStack.class)
public abstract class ItemStackDeserializationMixin {
    @WrapOperation(method = "of", at = @At(value = "NEW",
            target = "(Lnet/minecraft/nbt/CompoundTag;)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private static ItemStack meldrite$recordReadFailure(CompoundTag tag, Operation<ItemStack> original) {
        try {
            return original.call(tag);
        } catch (RuntimeException failure) {
            NativeItemDeserialization.recordFailure(tag, failure);
            throw failure;
        }
    }
}
