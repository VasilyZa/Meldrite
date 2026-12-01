package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeFluidEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlowingFluid.class)
public abstract class FluidFlowEventsMixin {
    @WrapOperation(method = {"spread", "spreadToSides"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/material/FlowingFluid;canSpreadTo(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/world/level/material/Fluid;)Z"),
            require = 2)
    private boolean meldrite$flow(FlowingFluid fluid, BlockGetter world, BlockPos source, BlockState sourceState,
            Direction direction, BlockPos target, BlockState targetState, FluidState targetFluid, Fluid flowing,
            Operation<Boolean> original, @Cancellable CallbackInfo callback) {
        if (!original.call(fluid, world, source, sourceState, direction, target, targetState, targetFluid, flowing)) {
            return false;
        }
        if (!(world instanceof Level level)) return true;
        var result = NativeFluidEvents.flow(level, source, sourceState, direction, target, targetState);
        if (!result.sourceUnchanged() || direction == Direction.DOWN && !result.allowed()) callback.cancel();
        return result.allowed();
    }
}
