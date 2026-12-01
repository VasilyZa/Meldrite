package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(BaseFireBlock.class)
public abstract class BaseFireBlockFireEventsMixin {
    @WrapOperation(method = "onPlace", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 1)
    private boolean meldrite$unsupportedFire(Level world, BlockPos pos, boolean moving, Operation<Boolean> original,
            @Local(argsOnly = true, ordinal = 0) BlockState state) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, moving);
        var change = NativeNaturalBlockEvents.fadeRemoval(world, pos, state);
        return change.unchanged() && NativeNaturalBlockState.remove(world, pos, moving, change.state(), original);
    }
}
