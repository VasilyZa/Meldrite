package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(VineBlock.class)
public abstract class VineSpreadEventsMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
            require = 9)
    private boolean meldrite$spread(ServerLevel world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockPos source,
            @Local(argsOnly = true) BlockState sourceState, @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed, flags);
        // Updating this vine's own attachment faces belongs to its native support algorithm.
        if (pos.equals(source)) {
            if (!NativeNaturalBlockState.matches(world, source, sourceState)) {
                callback.cancel();
                return false;
            }
            return original.call(world, pos, proposed, flags);
        }
        var change = NativeNaturalBlockEvents.spread(world, pos, proposed, flags, source, sourceState);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state(), flags);
        if (!written || !change.applied()) callback.cancel();
        return written;
    }
}
