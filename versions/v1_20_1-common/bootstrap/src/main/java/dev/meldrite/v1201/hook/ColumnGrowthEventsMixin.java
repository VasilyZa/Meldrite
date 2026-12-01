package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({SugarCaneBlock.class, CactusBlock.class})
public abstract class ColumnGrowthEventsMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), require = 1)
    private void meldrite$capture(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            CallbackInfo callback, @Share("meldrite$beforeGrowth") LocalRef<BlockState> before) {
        before.set(state);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$growTop(ServerLevel world, BlockPos pos, BlockState state, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos source,
            @Share("meldrite$beforeGrowth") LocalRef<BlockState> before,
            @Share("meldrite$columnGrowth") LocalRef<NativeNaturalBlockEvents.Change> growth,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state);
        var change = NativeNaturalBlockEvents.grow(world, pos, state, 3, source, before.get());
        growth.set(change);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        if (!written || !change.applied() || !change.state().is(state.getBlock())) callback.cancel();
        return written;
    }

    // The lower age counter belongs to the same growth action and has no second GrowEvent.
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 2)
    private boolean meldrite$counter(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Share("meldrite$beforeGrowth") LocalRef<BlockState> before,
            @Share("meldrite$columnGrowth") LocalRef<NativeNaturalBlockEvents.Change> growth,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state, flags);
        if (!NativeNaturalBlockState.matches(world, pos, before.get())
                || growth.get() != null && !growth.get().applied()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, state, flags);
        if (!written || !NativeNaturalBlockState.matches(world, pos, state)) callback.cancel();
        return written;
    }
}
