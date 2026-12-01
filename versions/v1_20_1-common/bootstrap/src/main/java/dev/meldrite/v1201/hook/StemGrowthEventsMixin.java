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
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(StemBlock.class)
public abstract class StemGrowthEventsMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), require = 1)
    private void meldrite$capture(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            CallbackInfo callback, @Share("meldrite$beforeGrowth") LocalRef<BlockState> before) {
        before.set(state);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$age(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Share("meldrite$beforeGrowth") LocalRef<BlockState> before,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeNaturalBlockEvents.grow(world, pos, before.get(), state, flags);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state(), flags);
        if (!written || !change.applied()) callback.cancel();
        return written;
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$fruit(ServerLevel world, BlockPos pos, BlockState state, Operation<Boolean> original,
            @Local(argsOnly = true) BlockPos source,
            @Share("meldrite$beforeGrowth") LocalRef<BlockState> before,
            @Share("meldrite$fruitGrowth") LocalRef<NativeNaturalBlockEvents.Change> fruit,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state);
        var change = NativeNaturalBlockEvents.grow(world, pos, state, 3, source, before.get());
        fruit.set(change);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        if (!written || !change.applied() || !change.state().is(state.getBlock())) callback.cancel();
        return written;
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$attach(ServerLevel world, BlockPos pos, BlockState state, Operation<Boolean> original,
            @Share("meldrite$fruitGrowth") LocalRef<NativeNaturalBlockEvents.Change> fruit,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state);
        if (fruit.get() != null && !fruit.get().applied()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, state);
        if (!written || !NativeNaturalBlockState.matches(world, pos, state)) callback.cancel();
        return written;
    }

    @WrapOperation(method = "performBonemeal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$bonemeal(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Share("meldrite$bonemealGrowth") LocalRef<NativeNaturalBlockEvents.Change> growth,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeNaturalBlockEvents.grow(world, pos, before, state, flags);
        growth.set(change);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state(), flags);
        if (!written || !change.applied()) callback.cancel();
        return written;
    }

    @WrapOperation(method = "performBonemeal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;randomTick(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V"), require = 1)
    private void meldrite$matureTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            Operation<Void> original,
            @Share("meldrite$bonemealGrowth") LocalRef<NativeNaturalBlockEvents.Change> growth) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(state, world, pos, random);
            return;
        }
        var change = growth.get();
        BlockState accepted = change == null ? state : change.state();
        if ((change == null || change.applied()) && accepted.is(state.getBlock())
                && accepted.hasProperty(StemBlock.AGE) && accepted.getValue(StemBlock.AGE) == StemBlock.MAX_AGE
                && NativeNaturalBlockState.matches(world, pos, accepted)) {
            original.call(accepted, world, pos, random);
        }
    }
}
