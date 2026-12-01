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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CommandBlock;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CommandBlock.class)
public abstract class CommandBlockRedstoneEventsMixin {
    @Inject(method = "neighborChanged", at = @At("HEAD"), require = 1)
    private void meldrite$thread(BlockState state, Level world, BlockPos pos, Block source, BlockPos sourcePos,
            boolean moving, CallbackInfo callback) {
        NativeRedstoneState.requireThread(world);
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;hasNeighborSignal(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean meldrite$signal(Level world, BlockPos pos, Operation<Boolean> original,
            @Local(argsOnly = true) BlockState state, @Local CommandBlockEntity entity,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos);
        var watch = NativeRedstoneState.watch(world, pos, state);
        if (!NativeRedstoneState.ready(watch) || watch.entity() != entity) {
            callback.cancel();
            return false;
        }
        boolean proposed = original.call(world, pos);
        // The native neighbor callback writes powered even when its input stays constant.
        var change = NativeRedstoneEvents.positive(watch, entity.isPowered() ? 15 : 0, proposed ? 15 : 0, true);
        shared.set(change);
        if (!change.allowed()) callback.cancel();
        return change.current() > 0;
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/CommandBlockEntity;setPowered(Z)V"), require = 1)
    private void meldrite$powered(CommandBlockEntity entity, boolean powered, Operation<Void> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        var change = shared.get();
        if (change == null) {
            original.call(entity, powered);
            return;
        }
        if (!change.allowed() || change.watch().entity() != entity) {
            callback.cancel();
            return;
        }
        original.call(entity, powered);
        if (!change.watch().commandPoweredWritten(powered)) callback.cancel();
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/CommandBlockEntity;markConditionMet()Z"), require = 1)
    private boolean meldrite$condition(CommandBlockEntity entity, Operation<Boolean> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        var change = shared.get();
        if (change == null) return original.call(entity);
        if (!change.allowed() || change.watch().entity() != entity) {
            callback.cancel();
            return false;
        }
        boolean condition = original.call(entity);
        if (!change.watch().commandConditionWritten()) callback.cancel();
        return condition;
    }
}
