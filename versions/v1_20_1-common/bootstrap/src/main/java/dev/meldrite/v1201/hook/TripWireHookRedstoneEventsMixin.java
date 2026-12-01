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
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TripWireHookBlock.class)
public abstract class TripWireHookRedstoneEventsMixin {
    @Inject(method = "calculateState", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$entry(Level world, BlockPos pos, BlockState state, boolean removing, boolean notify,
            int changedIndex, BlockState changedState, CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return;
        if (!NativeRedstoneState.ready(NativeRedstoneState.watch(world, pos, removing ? null : state))) {
            callback.cancel();
        }
    }

    @Inject(method = "calculateState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/TripWireHookBlock;defaultBlockState()Lnet/minecraft/world/level/block/state/BlockState;"),
            cancellable = true, require = 1)
    private void meldrite$approve(Level world, BlockPos pos, BlockState state, boolean removing, boolean notify,
            int changedIndex, BlockState changedState, CallbackInfo callback,
            @Local(index = 12) boolean powered, @Local(index = 13) int distance,
            @Local(index = 14) BlockState[] line,
            @Share("meldrite$redstoneLine") LocalRef<NativeRedstoneState.Batch> shared) {
        if (!NativeRedstoneEvents.enabled(world)) return;
        var batch = NativeRedstoneState.tripwire(world, pos, state, removing, distance, line, changedIndex);
        if (!NativeRedstoneEvents.tripwire(batch, removing, powered)) {
            callback.cancel();
            return;
        }
        shared.set(batch);
    }

    @WrapOperation(method = "calculateState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 3)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original,
            @Share("meldrite$redstoneLine") LocalRef<NativeRedstoneState.Batch> shared,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var batch = shared.get();
        if (batch == null || batch.at(pos) == null || !batch.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, state, flags);
        if (!batch.written(pos, state)) callback.cancel();
        return written;
    }
}
