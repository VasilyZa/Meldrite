package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(CactusBlock.class)
public abstract class CactusGrowthEventsMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;neighborChanged(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;Z)V"), require = 1)
    private void meldrite$acceptedTop(ServerLevel world, BlockState state, BlockPos pos, Block block,
            BlockPos source, boolean moving, Operation<Void> original) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(world, state, pos, block, source, moving);
            return;
        }
        if (!NativeNaturalBlockState.matches(world, source, state) || !NativeNaturalBlockState.loaded(world, pos)) return;
        original.call(world, world.getBlockState(pos), pos, block, source, moving);
    }
}
