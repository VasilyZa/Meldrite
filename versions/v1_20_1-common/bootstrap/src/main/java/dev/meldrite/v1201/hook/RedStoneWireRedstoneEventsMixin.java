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
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RedStoneWireBlock.class)
public abstract class RedStoneWireRedstoneEventsMixin {
    @WrapOperation(method = "updatePowerStrength", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/RedStoneWireBlock;calculateTargetStrength(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)I"), require = 1)
    private int meldrite$current(RedStoneWireBlock wire, Level world, BlockPos pos, Operation<Integer> original,
            @Local(argsOnly = true) BlockState before,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(wire, world, pos);
        var watch = NativeRedstoneState.watch(world, pos, before);
        int oldCurrent = before.getValue(RedStoneWireBlock.POWER);
        if (!NativeRedstoneState.ready(watch)) {
            callback.cancel();
            return oldCurrent;
        }
        int proposed = original.call(wire, world, pos);
        var change = NativeRedstoneEvents.analog(watch, oldCurrent, proposed);
        shared.set(change);
        if (!change.allowed()) callback.cancel();
        return change.current();
    }

    @WrapOperation(method = "updatePowerStrength", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = shared.get();
        boolean written = change != null && NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }
}
