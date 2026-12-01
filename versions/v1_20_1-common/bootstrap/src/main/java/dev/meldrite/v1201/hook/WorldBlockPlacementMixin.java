package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeBlockPlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
public abstract class WorldBlockPlacementMixin {
    @WrapOperation(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/chunk/LevelChunk;setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;"))
    private BlockState meldrite$placementFlags(LevelChunk chunk, BlockPos position, BlockState state, boolean moved,
            Operation<BlockState> original,
            BlockPos originalPosition, BlockState originalState, int flags, int depth) {
        return NativeBlockPlacement.setBlockState(chunk, position, state, flags, () -> original.call(chunk, position, state, moved));
    }
}
