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

@Mixin(LevelChunk.class)
public abstract class ChunkBlockPlacementMixin {
    /** Paper's fourth argument controls placement side effects through the existing native write. */
    public BlockState setBlockState(BlockPos position, BlockState state, boolean moved, boolean doPlace) {
        LevelChunk chunk = (LevelChunk) (Object) this;
        return NativeBlockPlacement.setBlockState(chunk, position, state, doPlace ? 0 : NativeBlockPlacement.NO_PLACE,
                () -> chunk.setBlockState(position, state, moved));
    }

    @WrapOperation(method = "setBlockState(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)Lnet/minecraft/world/level/block/state/BlockState;", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/state/BlockState;onPlace(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Z)V"))
    private void meldrite$onBlockAdded(BlockState state, Level world, BlockPos position, BlockState previous, boolean moved,
            Operation<Void> original) {
        if (NativeBlockPlacement.placementEnabled(world, position, state)) original.call(state, world, position, previous, moved);
    }
}
