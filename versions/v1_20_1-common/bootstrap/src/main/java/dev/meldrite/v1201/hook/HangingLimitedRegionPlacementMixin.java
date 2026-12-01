package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import dev.meldrite.v1201.compat.NativeLimitedRegionHangingPlacement;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({HangingEntity.class, ItemFrame.class})
public abstract class HangingLimitedRegionPlacementMixin implements NativeLimitedRegionHangingPlacement.HangingHook {
    @WrapMethod(method = "survives", require = 1)
    private boolean meldrite$boundedSurvival(Operation<Boolean> original) {
        return NativeLimitedRegionHangingPlacement.evaluate((HangingEntity) (Object) this, () -> original.call());
    }

    @WrapOperation(method = "survives", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;noCollision(Lnet/minecraft/world/entity/Entity;)Z"), require = 1, allow = 1)
    private boolean meldrite$boundedCollision(Level level, Entity entity, Operation<Boolean> original) {
        HangingEntity hanging = (HangingEntity) (Object) this;
        if (NativeLimitedRegionEntities.owner(hanging) == null) return original.call(level, entity);
        return NativeLimitedRegionHangingPlacement.noCollision(hanging);
    }

    @WrapOperation(method = "survives", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
            require = 1, allow = 1)
    private BlockState meldrite$boundedSupport(Level level, BlockPos position, Operation<BlockState> original) {
        HangingEntity hanging = (HangingEntity) (Object) this;
        if (NativeLimitedRegionEntities.owner(hanging) == null) return original.call(level, position);
        return NativeLimitedRegionHangingPlacement.blockState(hanging, position);
    }

    @WrapOperation(method = "survives", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;"),
            require = 1, allow = 1)
    private List<Entity> meldrite$boundedOverlap(Level level, Entity except, AABB box,
            Predicate<? super Entity> predicate, Operation<List<Entity>> original) {
        HangingEntity hanging = (HangingEntity) (Object) this;
        if (NativeLimitedRegionEntities.owner(hanging) == null) return original.call(level, except, box, predicate);
        return NativeLimitedRegionHangingPlacement.entities(hanging, except, box, predicate);
    }

}
