package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FenceGateBlock.class)
public abstract class FenceGateRedstoneEventsMixin {
    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;hasNeighborSignal(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean meldrite$signal(Level world, BlockPos pos, Operation<Boolean> original,
            @Local(argsOnly = true) BlockState state,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos);
        var watch = NativeRedstoneState.watch(world, pos, state);
        if (!NativeRedstoneState.ready(watch)) {
            callback.cancel();
            return state.getValue(FenceGateBlock.POWERED);
        }
        boolean proposed = original.call(world, pos);
        var change = NativeRedstoneEvents.positive(watch, state.getValue(FenceGateBlock.POWERED) ? 15 : 0,
                proposed ? 15 : 0);
        shared.set(change);
        if (!change.allowed()) callback.cancel();
        return change.current() > 0;
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        var change = shared.get();
        if (change == null) return original.call(world, pos, state, flags);
        boolean written = NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }
}
