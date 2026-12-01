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
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BasePressurePlateBlock.class)
public abstract class BasePressurePlateRedstoneEventsMixin {
    @WrapOperation(method = "checkPressed", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BasePressurePlateBlock;getSignalStrength(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)I"), require = 1)
    private int meldrite$current(BasePressurePlateBlock plate, Level world, BlockPos pos,
            Operation<Integer> original, @Local(argsOnly = true) BlockState before,
            @Local(argsOnly = true) int oldCurrent,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(plate, world, pos);
        var watch = NativeRedstoneState.watch(world, pos, before);
        if (!NativeRedstoneState.ready(watch)) {
            callback.cancel();
            return oldCurrent;
        }
        int proposed = original.call(plate, world, pos);
        var change = before.hasProperty(BlockStateProperties.POWERED)
                ? NativeRedstoneEvents.positive(watch, oldCurrent, proposed)
                : NativeRedstoneEvents.analog(watch, oldCurrent, proposed);
        shared.set(change);
        if (!change.allowed()) callback.cancel();
        return change.current();
    }

    @WrapOperation(method = "checkPressed", at = @At(value = "INVOKE",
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
