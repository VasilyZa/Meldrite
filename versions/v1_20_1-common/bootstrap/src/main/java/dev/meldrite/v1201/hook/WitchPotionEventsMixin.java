package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeWitchBehavior;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Witch.class)
public abstract class WitchPotionEventsMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/alchemy/PotionUtils;setPotion(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/alchemy/Potion;)Lnet/minecraft/world/item/ItemStack;"))
    private ItemStack meldrite$ready(ItemStack stack, Potion potion, Operation<ItemStack> original) {
        return NativeWitchBehavior.prepare((Witch) (Object) this, original.call(stack, potion));
    }
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/item/alchemy/PotionUtils;getMobEffects(Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;"))
    private java.util.List<MobEffectInstance> meldrite$consume(ItemStack potion, Operation<java.util.List<MobEffectInstance>> original) {
        return NativeWitchBehavior.consume((Witch) (Object) this, potion);
    }
    @Inject(method = "performRangedAttack", at = @At("HEAD"), cancellable = true)
    private void meldrite$throw(LivingEntity target, float charge, CallbackInfo callback) {
        NativeWitchBehavior.attack((Witch) (Object) this, target);
        callback.cancel();
    }
}
