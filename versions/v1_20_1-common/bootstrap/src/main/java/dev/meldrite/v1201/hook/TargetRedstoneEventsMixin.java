package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(TargetBlock.class)
public abstract class TargetRedstoneEventsMixin {
    @WrapOperation(method = "setOutputPower", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private static boolean meldrite$hit(LevelAccessor accessor, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!(accessor instanceof Level world) || !NativeRedstoneEvents.enabled(world)) {
            return original.call(accessor, pos, state, flags);
        }
        var change = NativeRedstoneEvents.analog(world, pos, before, state, BlockStateProperties.POWER);
        BlockState after = state.setValue(BlockStateProperties.POWER, change.current());
        boolean written = NativeRedstoneEvents.commit(world, pos, after, flags, change, original);
        if (!written || change.current() == 0) callback.cancel();
        return written;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$release(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.analog(world, pos, before, state, BlockStateProperties.POWER);
        BlockState after = state.setValue(BlockStateProperties.POWER, change.current());
        boolean written = NativeRedstoneEvents.commit(world, pos, after, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }

    @WrapOperation(method = "onPlace", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$placementReset(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true, ordinal = 0) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.analog(world, pos, before, state, BlockStateProperties.POWER);
        BlockState after = state.setValue(BlockStateProperties.POWER, change.current());
        boolean written = NativeRedstoneEvents.commit(world, pos, after, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }
}
