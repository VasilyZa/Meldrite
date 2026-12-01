package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import dev.meldrite.v1201.compat.NativeLimitedRegionHangingPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.level.LevelReader;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(HangingEntity.class)
public abstract class HangingLimitedRegionSupportMixin {
    @WrapOperation(method = "survives", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/block/Block;canSupportCenter(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"),
            require = 1, allow = 1)
    private boolean meldrite$boundedSupport(LevelReader level, BlockPos position, Direction direction,
            Operation<Boolean> original) {
        HangingEntity hanging = (HangingEntity) (Object) this;
        if (NativeLimitedRegionEntities.owner(hanging) == null) return original.call(level, position, direction);
        return original.call(NativeLimitedRegionHangingPlacement.supportAccess(hanging, position), position, direction);
    }
}
