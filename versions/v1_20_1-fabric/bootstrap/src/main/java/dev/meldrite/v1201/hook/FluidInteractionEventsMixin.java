package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LiquidBlock.class)
public abstract class FluidInteractionEventsMixin {
    @WrapOperation(method = "shouldSpreadLiquid", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"),
            require = 2)
    private boolean meldrite$form(Level world, BlockPos pos, BlockState proposed, Operation<Boolean> original,
            Level owner, BlockPos target, BlockState before, @Local Direction direction,
            @Cancellable CallbackInfoReturnable<Boolean> callback) {
        var change = NativeNaturalBlockEvents.form(world, pos, before, proposed, 3,
                pos.relative(direction.getOpposite()));
        if (!change.unchanged()) {
            callback.setReturnValue(false);
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        if (!written || !change.applied()) callback.setReturnValue(false);
        return written;
    }
}
