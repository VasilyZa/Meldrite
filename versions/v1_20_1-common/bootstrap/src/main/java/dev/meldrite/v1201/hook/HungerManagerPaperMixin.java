package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.bridge.HungerManagerPaperAccess;
import dev.meldrite.v1201.compat.FoodDataEventAccess;
import dev.meldrite.v1201.compat.NativeFoodEvents;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Paper hunger timing and food callbacks on the native hunger manager. */
@Mixin(FoodData.class)
public abstract class HungerManagerPaperMixin implements HungerManagerPaperAccess, FoodDataEventAccess {
    @Unique private final NativeFoodEvents.State meldrite$foodEventState = new NativeFoodEvents.State();
    private int meldrite$saturatedRegenRate = 10;
    private int meldrite$unsaturatedRegenRate = 80;
    private int meldrite$starvationRate = 80;

    @Override public int meldrite$getSaturatedRegenRate() { return meldrite$saturatedRegenRate; }
    @Override public void meldrite$setSaturatedRegenRate(int ticks) { meldrite$saturatedRegenRate = requirePositive(ticks); }
    @Override public int meldrite$getUnsaturatedRegenRate() { return meldrite$unsaturatedRegenRate; }
    @Override public void meldrite$setUnsaturatedRegenRate(int ticks) { meldrite$unsaturatedRegenRate = requirePositive(ticks); }
    @Override public int meldrite$getStarvationRate() { return meldrite$starvationRate; }
    @Override public void meldrite$setStarvationRate(int ticks) { meldrite$starvationRate = requirePositive(ticks); }

    @Override public NativeFoodEvents.State meldrite$foodEventState() { return meldrite$foodEventState; }

    @Inject(method = {"eat(IF)V", "setFoodLevel", "setSaturation", "setExhaustion", "addExhaustion", "readAdditionalSaveData"},
            at = @At("HEAD"), require = 1)
    private void meldrite$foodChanged(CallbackInfo callback) {
        meldrite$foodEventState.changed();
    }

    // Forge's two-argument overload delegates to its entity-sensitive overload.
    @WrapOperation(method = "eat(Lnet/minecraft/world/item/Item;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(IF)V"), require = 0)
    private void meldrite$itemNutrition(FoodData food, int nutrition, float saturation, Operation<Void> original,
            Item item, ItemStack stack) {
        NativeFoodEvents.applyItemNutrition(food, nutrition, saturation, stack, original);
    }

    @WrapMethod(method = "tick", require = 1)
    private void meldrite$tickOnce(Player player, Operation<Void> original) {
        NativeFoodEvents.tick((FoodData) (Object) this, player, original);
    }

    @WrapOperation(method = "tick", at = @At(value = "FIELD", opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/food/FoodData;foodLevel:I"), require = 1)
    private void meldrite$hunger(FoodData food, int level, Operation<Void> original, Player player) {
        NativeFoodEvents.consumeHunger(food, level, player, original);
    }

    @ModifyConstant(method = "tick", constant = @Constant(intValue = 10))
    private int meldrite$saturatedRate(int ignored) { return meldrite$saturatedRegenRate; }

    @ModifyConstant(method = "tick", constant = @Constant(intValue = 80, ordinal = 0))
    private int meldrite$unsaturatedRate(int ignored) { return meldrite$unsaturatedRegenRate; }

    @ModifyConstant(method = "tick", constant = @Constant(intValue = 80, ordinal = 1))
    private int meldrite$starvationRate(int ignored) { return meldrite$starvationRate; }

    private static int requirePositive(int ticks) {
        if (ticks < 1) throw new IllegalArgumentException("Regen rate must be positive");
        return ticks;
    }
}
