package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LecternBlock.class)
public abstract class LecternRedstoneEventsMixin {
    @WrapOperation(method = "resetBookState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private static boolean meldrite$bookReset(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Local(ordinal = 1) LocalRef<BlockState> resetState,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var watch = NativeRedstoneState.watch(world, pos, before);
        var change = NativeRedstoneEvents.positive(watch, before.getValue(LecternBlock.POWERED) ? 15 : 0,
                state.getValue(LecternBlock.POWERED) ? 15 : 0);
        // HAS_BOOK follows the book operation even when the plugin retains the pulse.
        BlockState after = state.setValue(LecternBlock.POWERED, change.current() > 0);
        boolean written = NativeRedstoneEvents.commit(world, pos, after, flags, change, original);
        if (!written) callback.cancel();
        else resetState.set(after);
        return written;
    }

    @WrapOperation(method = "changePowered", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private static boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.binary(world, pos, before, state, LecternBlock.POWERED, false);
        boolean written = NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) {
            NativeRedstoneEvents.rejected(world, pos);
            callback.cancel();
        }
        return written;
    }

    @WrapOperation(method = "signalPageChange", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/LecternBlock;changePowered(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"), require = 1)
    private static void meldrite$page(Level world, BlockPos pos, BlockState state, boolean powered,
            Operation<Void> original, @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) {
            original.call(world, pos, state, powered);
            return;
        }
        var watch = NativeRedstoneState.watch(world, pos, state);
        if (!NativeRedstoneState.ready(watch)) {
            callback.cancel();
            return;
        }
        try (var attempt = NativeRedstoneEvents.attempt(world, pos)) {
            original.call(world, pos, state, powered);
            if (!attempt.accepted() || !watch.written(state.setValue(LecternBlock.POWERED, powered))) {
                callback.cancel();
            }
        }
    }
}
