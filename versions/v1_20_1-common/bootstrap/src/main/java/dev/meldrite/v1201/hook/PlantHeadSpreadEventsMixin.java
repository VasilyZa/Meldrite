package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.GrowingPlantBlock;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GrowingPlantHeadBlock.class)
public abstract class PlantHeadSpreadEventsMixin extends GrowingPlantBlock {
    protected PlantHeadSpreadEventsMixin(BlockBehaviour.Properties properties, Direction direction,
            VoxelShape shape, boolean fluidTicks) {
        super(properties, direction, shape, fluidTicks);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$spread(ServerLevel world, BlockPos pos, BlockState proposed,
            Operation<Boolean> original, @Local(argsOnly = true) BlockPos source,
            @Local(argsOnly = true) BlockState before, @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed);
        var change = NativeNaturalBlockEvents.spread(world, pos, proposed, 3, source, before);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        if (!written) callback.cancel();
        return written;
    }

    @Inject(method = "performBonemeal", at = @At("HEAD"), require = 1)
    private void meldrite$initialHead(ServerLevel world, RandomSource random, BlockPos pos, BlockState state,
            CallbackInfo callback, @Share("meldrite$growingHead") LocalRef<BlockState> head) {
        head.set(state);
    }

    @WrapOperation(method = "performBonemeal", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$bonemeal(ServerLevel world, BlockPos pos, BlockState proposed,
            Operation<Boolean> original, @Share("meldrite$growingHead") LocalRef<BlockState> head,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed);
        // Each accepted head becomes the source of the next segment in the native loop.
        BlockPos source = pos.relative(this.growthDirection.getOpposite());
        var change = NativeNaturalBlockEvents.spread(world, pos, proposed, 3, source, head.get());
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        head.set(change.state());
        if (!written || change.state() != proposed || !NativeNaturalBlockState.matches(world, pos, change.state())) {
            callback.cancel();
        }
        return written;
    }
}
