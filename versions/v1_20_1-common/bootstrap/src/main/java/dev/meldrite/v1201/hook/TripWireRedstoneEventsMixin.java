package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TripWireBlock.class)
public abstract class TripWireRedstoneEventsMixin {
    @Inject(method = "checkPressed", at = @At("HEAD"), require = 1)
    private void meldrite$thread(Level world, BlockPos pos, CallbackInfo callback) {
        NativeRedstoneState.requireThread(world);
    }

    @WrapOperation(method = "checkPressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$trigger(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        // The string detects entities. Its hooks emit the redstone event at their signal commits.
        var watch = NativeRedstoneState.watch(world, pos, state.cycle(TripWireBlock.POWERED));
        if (!NativeRedstoneState.ready(watch)) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, state, flags);
        if (!written || !watch.written(state)) callback.cancel();
        return written;
    }
}
