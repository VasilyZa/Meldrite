package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeFluidEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FlowingFluid.class)
public abstract class FluidLevelEventsMixin {
    @Inject(method = "tick", at = @At("HEAD"), require = 1)
    private void meldrite$observe(Level world, BlockPos pos, FluidState fluid, CallbackInfo callback,
            @Share("meldrite$fluidBefore") LocalRef<NativeNaturalBlockState.Watch> before) {
        if (NativeNaturalBlockEvents.enabled(world)) {
            // A level change has just one position. Observe it before native/Mod fluid calculations.
            before.set(NativeNaturalBlockState.watch((ServerLevel) world, pos, null));
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
            require = 2)
    private boolean meldrite$level(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Share("meldrite$fluidBefore") LocalRef<NativeNaturalBlockState.Watch> before,
            @Local(ordinal = 0) int delay, @Cancellable CallbackInfo callback) {
        var change = NativeFluidEvents.level(world, pos, proposed, before.get());
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state(), flags);
        if (!written || !change.applied()) {
            callback.cancel();
        } else if (change.state() != proposed) {
            // A changed fluid is processed by its own next tick with its accepted native state.
            FluidState accepted = change.state().getFluidState();
            if (!accepted.isEmpty()) {
                int nextDelay = accepted.getType() == proposed.getFluidState().getType()
                        ? delay : accepted.getType().getTickDelay(world);
                world.scheduleTick(pos, accepted.getType(), nextDelay);
            }
            if (flags == 2) world.updateNeighborsAt(pos, change.state().getBlock());
            callback.cancel();
        }
        return written;
    }
}
