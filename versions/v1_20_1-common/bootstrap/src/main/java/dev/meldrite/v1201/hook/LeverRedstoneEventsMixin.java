package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LeverBlock.class)
public abstract class LeverRedstoneEventsMixin {
    @WrapOperation(method = "pull", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Cancellable CallbackInfoReturnable<BlockState> callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        // pull has already cycled its state parameter at this invocation.
        BlockState before = state.cycle(LeverBlock.POWERED);
        var change = NativeRedstoneEvents.binary(world, pos, before, state, LeverBlock.POWERED, false);
        boolean written = NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) callback.setReturnValue(before);
        return written;
    }

    @WrapOperation(method = "use", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/LeverBlock;pull(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 1)
    private BlockState meldrite$interaction(LeverBlock lever, BlockState state, Level world, BlockPos pos,
            Operation<BlockState> original, @Cancellable CallbackInfoReturnable<InteractionResult> callback) {
        BlockState result = original.call(lever, state, world, pos);
        if (result == state && NativeRedstoneEvents.enabled(world)) {
            callback.setReturnValue(InteractionResult.CONSUME);
        }
        return result;
    }
}
