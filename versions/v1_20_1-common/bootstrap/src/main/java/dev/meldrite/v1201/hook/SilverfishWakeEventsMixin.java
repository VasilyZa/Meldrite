package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.entity.monster.Silverfish$SilverfishWakeUpFriendsGoal")
public abstract class SilverfishWakeEventsMixin {
    @Shadow @Final private Silverfish silverfish;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private boolean meldrite$release(Level world, BlockPos pos, boolean drops, Entity entity,
            Operation<Boolean> original, @Local BlockState before) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, drops, entity);
        var change = NativeEntityBlockEvents.change(silverfish, world, pos, before, Blocks.AIR.defaultBlockState());
        return change.unchanged() && original.call(world, pos, drops, entity);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$restoreHost(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Local BlockState before) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed, flags);
        var change = NativeEntityBlockEvents.change(silverfish, world, pos, before, proposed);
        return change.unchanged() && original.call(world, pos, proposed, flags);
    }
}
