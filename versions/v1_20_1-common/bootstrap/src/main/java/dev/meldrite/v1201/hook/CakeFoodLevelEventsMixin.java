package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeFoodEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(CakeBlock.class)
public abstract class CakeFoodLevelEventsMixin {
    @WrapMethod(method = "eat", require = 1)
    private static InteractionResult meldrite$eatOnce(LevelAccessor world, BlockPos pos, BlockState block,
            Player player, Operation<InteractionResult> original) {
        return NativeFoodEvents.withCakeEating(world, pos, block, player, original);
    }

    @WrapOperation(method = "eat", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;eat(IF)V"),
            require = 1)
    private static void meldrite$nutrition(FoodData food, int nutrition, float saturation, Operation<Void> original,
            LevelAccessor world, BlockPos pos, BlockState block, Player player) {
        NativeFoodEvents.applyCakeNutrition(food, nutrition, saturation, world, pos, player, original);
    }

    @Inject(method = "eat", at = @At(value = "FIELD", opcode = Opcodes.GETSTATIC,
            target = "Lnet/minecraft/world/level/block/CakeBlock;BITES:Lnet/minecraft/world/level/block/state/properties/IntegerProperty;"),
            cancellable = true, require = 1)
    private static void meldrite$stillEating(LevelAccessor world, BlockPos pos, BlockState block,
            Player player, CallbackInfoReturnable<InteractionResult> callback) {
        if (NativeFoodEvents.cakeInterrupted(world, pos, player)) callback.setReturnValue(InteractionResult.FAIL);
    }
}
