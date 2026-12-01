package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import dev.meldrite.v1201.compat.NativeLimitedRegionHangingPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.LeashFenceKnotEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LeashFenceKnotEntity.class)
public abstract class LeashKnotLimitedRegionPlacementMixin implements NativeLimitedRegionHangingPlacement.KnotHook {
    @WrapMethod(method = "survives", require = 1)
    private boolean meldrite$boundedSurvival(Operation<Boolean> original) {
        return NativeLimitedRegionHangingPlacement.evaluate((HangingEntity) (Object) this, () -> original.call());
    }

    @WrapOperation(method = "survives", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
            require = 1, allow = 1)
    private BlockState meldrite$boundedFence(Level level, BlockPos position, Operation<BlockState> original) {
        HangingEntity hanging = (HangingEntity) (Object) this;
        if (NativeLimitedRegionEntities.owner(hanging) == null) return original.call(level, position);
        return NativeLimitedRegionHangingPlacement.blockState(hanging, position);
    }
}
