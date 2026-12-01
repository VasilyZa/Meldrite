package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.LavaFluid;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LavaFluid.class)
public abstract class LavaFluidFormEventsMixin {
    @WrapOperation(method = "spreadTo", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
            require = 1)
    private boolean meldrite$stone(LevelAccessor world, BlockPos pos, BlockState stone, int flags,
            Operation<Boolean> original, LevelAccessor owner, BlockPos target, BlockState before,
            Direction direction, FluidState fluid, @Cancellable CallbackInfo callback) {
        if (!(world instanceof Level level)) return original.call(world, pos, stone, flags);
        var change = NativeNaturalBlockEvents.form(level, pos, before, stone, flags, pos.above());
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state(), flags);
        if (!written || !change.applied()) callback.cancel();
        return written;
    }
}
