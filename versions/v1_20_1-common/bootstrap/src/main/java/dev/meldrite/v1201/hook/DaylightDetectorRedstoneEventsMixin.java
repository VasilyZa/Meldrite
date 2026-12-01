package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DaylightDetectorBlock.class)
public abstract class DaylightDetectorRedstoneEventsMixin {
    @WrapOperation(method = "updateSignalStrength", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private static boolean meldrite$commit(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.analog(world, pos, before, state, DaylightDetectorBlock.POWER);
        BlockState after = state.setValue(DaylightDetectorBlock.POWER, change.current());
        boolean written = NativeRedstoneEvents.commit(world, pos, after, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }
}
