package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DoorBlock.class)
public abstract class DoorRedstoneEventsMixin {
    @Inject(method = "neighborChanged", at = @At("HEAD"), require = 1)
    private void meldrite$thread(BlockState state, Level world, BlockPos pos, Block source, BlockPos sourcePos,
            boolean moving, CallbackInfo callback) {
        NativeRedstoneState.requireThread(world);
    }

    @Inject(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/DoorBlock;defaultBlockState()Lnet/minecraft/world/level/block/state/BlockState;"),
            cancellable = true, require = 1)
    private void meldrite$signal(BlockState state, Level world, BlockPos pos, Block source, BlockPos sourcePos,
            boolean moving, CallbackInfo callback, @Local(index = 7) LocalBooleanRef powered,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Share("meldrite$door") LocalRef<NativeRedstoneState.Batch> pair) {
        if (!NativeRedstoneEvents.enabled(world) || state.is(source)) return;
        var batch = NativeRedstoneState.door(world, pos, state);
        var change = NativeRedstoneEvents.positive(batch, state.getValue(DoorBlock.POWERED) ? 15 : 0,
                powered.get() ? 15 : 0);
        shared.set(change);
        pair.set(batch);
        if (!change.allowed() || batch == null || !batch.unchanged()) {
            callback.cancel();
            return;
        }
        powered.set(change.current() > 0);
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Share("meldrite$door") LocalRef<NativeRedstoneState.Batch> pair,
            @Cancellable CallbackInfo callback) {
        var change = shared.get();
        if (change == null) return original.call(world, pos, state, flags);
        if (pair.get() == null || !pair.get().unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }
}
