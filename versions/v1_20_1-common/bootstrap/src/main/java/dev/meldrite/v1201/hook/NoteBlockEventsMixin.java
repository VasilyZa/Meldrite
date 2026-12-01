package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import dev.meldrite.v1201.compat.NativeNoteBlockEvents;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(NoteBlock.class)
public abstract class NoteBlockEventsMixin {
    @Inject(method = "triggerEvent", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$observeNote(BlockState state, Level world, BlockPos pos, int type, int data,
            CallbackInfoReturnable<Boolean> callback,
            @Share("meldrite$note") LocalRef<NativeNaturalBlockState.Watch> pending) {
        if (!NativeNoteBlockEvents.enabled(world)) return;
        var watch = NativeNaturalBlockState.watch((ServerLevel) world, pos, pos.above());
        if (watch == null || watch.before() != state) callback.setReturnValue(false);
        else pending.set(watch);
    }

    @WrapOperation(method = "triggerEvent", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/properties/NoteBlockInstrument;isTunable()Z"), require = 1)
    private boolean meldrite$playNote(NoteBlockInstrument instrument, Operation<Boolean> original,
            @Share("meldrite$note") LocalRef<NativeNaturalBlockState.Watch> pending,
            @Local(argsOnly = true) LocalRef<BlockState> state,
            @Local LocalRef<NoteBlockInstrument> selected,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        if (pending.get() == null) return original.call(instrument);
        BlockState accepted = NativeNoteBlockEvents.play(pending.get(), state.get());
        if (accepted == null) {
            callback.setReturnValue(false);
            return false;
        }
        NoteBlockInstrument acceptedInstrument = accepted.getValue(NoteBlock.INSTRUMENT);
        state.set(accepted);
        selected.set(acceptedInstrument);
        return original.call(acceptedInstrument);
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;hasNeighborSignal(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean meldrite$redstone(Level world, BlockPos pos, Operation<Boolean> original,
            @Local(argsOnly = true, ordinal = 0) BlockState state,
            @Share("meldrite$notePower") LocalRef<NativeRedstoneEvents.Change> pending,
            @Cancellable CallbackInfo callback) {
        boolean powered = original.call(world, pos);
        if (!NativeRedstoneEvents.enabled(world) || state.getValue(NoteBlock.POWERED) == powered) return powered;
        var change = NativeRedstoneEvents.positive(NativeRedstoneState.watch(world, pos, state),
                state.getValue(NoteBlock.POWERED) ? 15 : 0, powered ? 15 : 0);
        pending.set(change);
        if (!change.allowed()) callback.cancel();
        return change.current() > 0;
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$commitPower(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original,
            @Share("meldrite$notePower") LocalRef<NativeRedstoneEvents.Change> pending) {
        var change = pending.get();
        return change == null ? original.call(world, pos, state, flags)
                : NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
    }
}
