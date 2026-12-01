package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ComparatorBlock.class)
public abstract class ComparatorRedstoneEventsMixin {
    @Shadow
    protected abstract boolean shouldTurnOn(Level world, BlockPos pos, BlockState state);

    @WrapOperation(method = "refreshOutputState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/ComparatorBlock;calculateOutputSignal(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)I"), require = 1)
    private int meldrite$current(ComparatorBlock comparator, Level world, BlockPos pos, BlockState state,
            Operation<Integer> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Share("meldrite$powered") LocalBooleanRef powered,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(comparator, world, pos, state);
        var watch = NativeRedstoneState.watch(world, pos, state);
        if (!NativeRedstoneState.ready(watch) || !(watch.entity() instanceof ComparatorBlockEntity)) {
            callback.cancel();
            return 0;
        }
        int proposed = original.call(comparator, world, pos, state);
        boolean before = state.getValue(ComparatorBlock.POWERED);
        boolean after = before;
        if (watch.output() != proposed || state.getValue(ComparatorBlock.MODE) == ComparatorMode.COMPARE) {
            // Evaluate the native predicate once before committing the BE output, so a veto leaves it intact.
            after = shouldTurnOn(world, pos, state);
        }
        var change = NativeRedstoneEvents.binary(watch, before, after, true);
        shared.set(change);
        powered.set(after);
        if (!change.allowed()) callback.cancel();
        return proposed;
    }

    @WrapOperation(method = "refreshOutputState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/entity/ComparatorBlockEntity;setOutputSignal(I)V"), require = 1)
    private void meldrite$output(ComparatorBlockEntity entity, int output, Operation<Void> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        var change = shared.get();
        if (change == null) {
            original.call(entity, output);
            return;
        }
        if (!change.allowed() || change.watch().entity() != entity) {
            callback.cancel();
            return;
        }
        original.call(entity, output);
        if (!change.watch().outputWritten(output)) callback.cancel();
    }

    @WrapOperation(method = "refreshOutputState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/ComparatorBlock;shouldTurnOn(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$powered(ComparatorBlock comparator, Level world, BlockPos pos, BlockState state,
            Operation<Boolean> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Share("meldrite$powered") LocalBooleanRef powered,
            @Cancellable CallbackInfo callback) {
        var change = shared.get();
        if (change == null) return original.call(comparator, world, pos, state);
        if (!change.allowed()) callback.cancel();
        return powered.get();
    }

    @WrapOperation(method = "refreshOutputState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 2)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original,
            @Share("meldrite$redstone") LocalRef<NativeRedstoneEvents.Change> shared,
            @Cancellable CallbackInfo callback) {
        var change = shared.get();
        if (change == null) return original.call(world, pos, state, flags);
        boolean written = NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }
}
