package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeFoodEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Retains Forge's stack- and entity-sensitive food property calculation. */
@Mixin(FoodData.class)
public abstract class FoodLevelEventsMixin {
    @WrapOperation(method = "eat(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/LivingEntity;)V",
            remap = false, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(IF)V", remap = true),
            require = 1)
    private void meldrite$nutrition(FoodData food, int nutrition, float saturation, Operation<Void> original,
            Item item, ItemStack stack, LivingEntity entity) {
        NativeFoodEvents.applyItemNutrition(food, nutrition, saturation, stack, original);
    }
}
