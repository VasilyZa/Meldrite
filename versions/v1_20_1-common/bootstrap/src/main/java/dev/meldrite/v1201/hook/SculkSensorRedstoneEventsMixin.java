package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SculkSensorBlock.class)
public abstract class SculkSensorRedstoneEventsMixin {
    @WrapOperation(method = "activate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$activate(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.analog(world, pos, before, state, SculkSensorBlock.POWER);
        if (!change.allowed() || change.current() == 0) {
            callback.cancel();
            return false;
        }
        BlockState after = state.setValue(SculkSensorBlock.POWER, change.current());
        boolean written = NativeRedstoneEvents.commit(world, pos, after, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }

    @WrapOperation(method = "deactivate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private static boolean meldrite$deactivate(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Share("meldrite$retained") LocalBooleanRef retained,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.analog(world, pos, before, state, SculkSensorBlock.POWER);
        // A retained positive output also retains the active phase.
        BlockState after = change.current() > 0 ? before.setValue(SculkSensorBlock.POWER, change.current()) : state;
        boolean written = NativeRedstoneEvents.commit(world, pos, after, flags, change, original);
        retained.set(change.current() > 0);
        if (!written || retained.get() && after == before) callback.cancel();
        return written;
    }

    @WrapOperation(method = "deactivate", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;scheduleTick(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;I)V"), require = 1)
    private static void meldrite$cooldown(Level world, BlockPos pos, Block block, int delay,
            Operation<Void> original, @Share("meldrite$retained") LocalBooleanRef retained) {
        if (!retained.get()) original.call(world, pos, block, delay);
    }
}
