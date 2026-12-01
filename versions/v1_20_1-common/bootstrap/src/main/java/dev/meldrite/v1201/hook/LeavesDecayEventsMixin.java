package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LeavesBlock.class)
public abstract class LeavesDecayEventsMixin {
    @Inject(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/LeavesBlock;dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"),
            cancellable = true, require = 1)
    private void meldrite$decay(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.leavesDecay(world, pos, state)) callback.cancel();
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 1)
    private boolean meldrite$removeLeaves(ServerLevel world, BlockPos pos, boolean moving,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState state) {
        return NativeNaturalBlockState.matches(world, pos, state) && original.call(world, pos, moving);
    }
}
