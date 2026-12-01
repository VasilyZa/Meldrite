package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HopperBlock.class)
public abstract class HopperRedstoneEventsMixin {
    @WrapOperation(method = "checkPoweredState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var watch = NativeRedstoneState.watch(world, pos, before);
        // Redstone power locks the hopper, so ENABLED has the inverse meaning.
        var change = NativeRedstoneEvents.positive(watch,
                before.getValue(HopperBlock.ENABLED) ? 0 : 15, state.getValue(HopperBlock.ENABLED) ? 0 : 15);
        BlockState after = state.setValue(HopperBlock.ENABLED, change.current() == 0);
        boolean written = NativeRedstoneEvents.commit(world, pos, after, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }
}
