package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpreadingSnowyDirtBlock.class)
public abstract class GrassSpreadEventsMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 2)
    private boolean meldrite$change(ServerLevel world, BlockPos pos, BlockState proposed,
            Operation<Boolean> original, @Local(argsOnly = true) BlockPos source,
            @Local(argsOnly = true) BlockState sourceState, @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed);
        var change = pos.equals(source)
                ? NativeNaturalBlockEvents.fade(world, pos, sourceState, proposed, 3)
                : NativeNaturalBlockEvents.spread(world, pos, proposed, 3, source, sourceState);
        if (!change.unchanged()) {
            if (!NativeNaturalBlockState.matches(world, source, sourceState)) callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        if (!pos.equals(source) && !NativeNaturalBlockState.matches(world, source, sourceState)) callback.cancel();
        return written;
    }
}
