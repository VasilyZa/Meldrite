package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.meldrite.v1201.compat.NativeLooting;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootingEnchantFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LootingEnchantFunction.class)
public abstract class LootingEnchantFunctionMixin {
    @Shadow @Final private NumberProvider value;
    @Shadow @Final private int limit;

    @ModifyVariable(method = "run", at = @At("STORE"), ordinal = 0, require = 1)
    private int meldrite$explicitLooting(int nativeModifier, ItemStack stack, LootContext context) {
        return NativeLooting.bonusModifier(context, nativeModifier);
    }

    @ModifyReturnValue(method = "run", at = @At("RETURN"), require = 1)
    private ItemStack meldrite$explicitLootingWithoutKiller(ItemStack stack, ItemStack input, LootContext context) {
        Integer explicit = context.getParamOrNull(NativeLooting.MODIFIER);
        if (explicit == null || explicit <= 0
                || context.getParamOrNull(LootContextParams.KILLER_ENTITY) instanceof LivingEntity) {
            return stack;
        }
        // The native bonus branch requires a living killer. Bukkit permits an explicit modifier without one.
        stack.grow(Math.round(explicit * value.getFloat(context)));
        if (limit > 0 && stack.getCount() > limit) stack.setCount(limit);
        return stack;
    }
}
