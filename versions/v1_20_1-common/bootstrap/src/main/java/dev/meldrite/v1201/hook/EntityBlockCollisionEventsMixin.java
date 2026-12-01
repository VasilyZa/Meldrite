package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.WaterlilyBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin({CropBlock.class, WaterlilyBlock.class})
public abstract class EntityBlockCollisionEventsMixin {
    @WrapOperation(method = "entityInside", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private boolean meldrite$destroy(Level world, BlockPos pos, boolean drops, Entity entity,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, drops, entity);
        var change = NativeEntityBlockEvents.change(entity, world, pos, before, Blocks.AIR.defaultBlockState());
        return change.unchanged() && original.call(world, pos, drops, entity);
    }
}
