package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ButtonBlock.class)
public abstract class ButtonRedstoneEventsMixin {
    @Inject(method = {"press", "checkPressed"}, at = @At("HEAD"), require = 2)
    private void meldrite$thread(BlockState state, Level world, BlockPos pos, CallbackInfo callback) {
        NativeRedstoneState.requireThread(world);
    }

    @WrapOperation(method = {"press", "checkPressed"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 2)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.binary(world, pos, before, state, ButtonBlock.POWERED, false);
        boolean written = NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) {
            NativeRedstoneEvents.rejected(world, pos);
            callback.cancel();
        }
        return written;
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/ButtonBlock;press(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"), require = 1)
    private void meldrite$interaction(ButtonBlock button, BlockState state, Level world, BlockPos pos,
            Operation<Void> original, @Cancellable CallbackInfoReturnable<InteractionResult> callback) {
        if (!NativeRedstoneEvents.enabled(world)) {
            original.call(button, state, world, pos);
            return;
        }
        try (var attempt = NativeRedstoneEvents.attempt(world, pos)) {
            original.call(button, state, world, pos);
            if (!attempt.accepted()
                    || NativeRedstoneState.watch(world, pos, state.setValue(ButtonBlock.POWERED, true)) == null) {
                callback.setReturnValue(InteractionResult.CONSUME);
            }
        }
    }
}
