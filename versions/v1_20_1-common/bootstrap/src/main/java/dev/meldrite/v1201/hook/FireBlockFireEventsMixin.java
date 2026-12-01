package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireBlock.class)
public abstract class FireBlockFireEventsMixin {
    @WrapMethod(method = "tick", require = 1)
    private void meldrite$fireTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            Operation<Void> original) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(state, world, pos, random);
            return;
        }
        try (var scope = NativeNaturalBlockState.beginFireTick(world, pos, state)) {
            if (NativeNaturalBlockState.fireCurrent(world)) original.call(state, world, pos, random);
        }
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$age(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state, flags);
        if (!NativeNaturalBlockState.fireCurrent(world)) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, state, flags);
        if (written && NativeNaturalBlockState.matches(world, pos, state)) {
            NativeNaturalBlockState.fireWritten(world, pos, state);
        } else {
            callback.cancel();
        }
        return written;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 4)
    private boolean meldrite$extinguish(ServerLevel world, BlockPos pos, boolean moving, Operation<Boolean> original,
            @Local(argsOnly = true) BlockState before, @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, moving);
        boolean removed = false;
        if (NativeNaturalBlockState.fireCurrent(world)) {
            var change = NativeNaturalBlockEvents.fadeRemoval(world, pos, before);
            if (change.unchanged()) {
                removed = NativeNaturalBlockState.remove(world, pos, moving, change.state(), original);
            }
        }
        // Every self-extinguish decision finishes this tick, including a cancelled fade.
        callback.cancel();
        return removed;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$spread(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockPos source,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state, flags);
        if (!NativeNaturalBlockState.fireCurrent(world)) {
            callback.cancel();
            return false;
        }
        var change = NativeNaturalBlockEvents.fireSpread(world, pos, state, flags, source);
        if (!change.unchanged()) {
            if (!NativeNaturalBlockState.fireCurrent(world)) callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state(), flags);
        if (!NativeNaturalBlockState.fireCurrent(world)) callback.cancel();
        return written;
    }

    @ModifyReturnValue(method = "updateShape", at = @At("RETURN"), require = 1)
    private BlockState meldrite$unsupportedFire(BlockState result, BlockState state, Direction direction,
            BlockState neighbor, LevelAccessor level, BlockPos pos, BlockPos neighborPos) {
        if (!result.isAir() || !(level instanceof ServerLevel world) || !NativeNaturalBlockEvents.enabled(world)) {
            return result;
        }
        var change = NativeNaturalBlockEvents.fade(world, pos, state, result, 3);
        if (change.unchanged()) return change.state();
        return state;
    }
}
