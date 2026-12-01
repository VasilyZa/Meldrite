package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PointedDripstoneBlock.class)
public abstract class PointedDripstoneChangeEventsMixin {
    @WrapOperation(method = "onProjectileHit", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 1)
    private boolean meldrite$destroy(Level world, BlockPos pos, boolean drops, Operation<Boolean> original,
            @Local(argsOnly = true) BlockState before, @Local(argsOnly = true) Projectile entity) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, drops);
        var change = NativeEntityBlockEvents.change(entity, world, pos, before, Blocks.AIR.defaultBlockState());
        return change.unchanged() && original.call(world, pos, drops);
    }
}
