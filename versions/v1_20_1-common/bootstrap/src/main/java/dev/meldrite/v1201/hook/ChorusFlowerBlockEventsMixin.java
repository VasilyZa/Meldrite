package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeChorusEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.ChorusFlowerBlock;
import net.minecraft.world.level.block.ChorusPlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChorusFlowerBlock.class)
public abstract class ChorusFlowerBlockEventsMixin {
    @WrapMethod(method = "randomTick", require = 1)
    private void meldrite$chorusTick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            Operation<Void> original) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(state, world, pos, random);
            return;
        }
        try (var scope = NativeChorusEvents.begin((ChorusFlowerBlock) (Object) this, world, pos, state)) {
            if (scope.entered()) original.call(state, world, pos, random);
        }
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 1)
    private BlockState meldrite$observeState(ServerLevel world, BlockPos pos, Operation<BlockState> original) {
        BlockState state = original.call(world, pos);
        NativeChorusEvents.observed(world, pos);
        return state;
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;isEmptyBlock(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean meldrite$observeEmpty(ServerLevel world, BlockPos pos, Operation<Boolean> original) {
        boolean empty = original.call(world, pos);
        NativeChorusEvents.observed(world, pos);
        return empty;
    }

    @WrapOperation(method = "allNeighborsEmpty", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelReader;isEmptyBlock(Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private static boolean meldrite$observeNeighbor(LevelReader world, BlockPos pos, Operation<Boolean> original) {
        boolean empty = original.call(world, pos);
        if (world instanceof Level level) NativeChorusEvents.observed(level, pos);
        return empty;
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/level/block/ChorusFlowerBlock;allNeighborsEmpty(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Z"), require = 1)
    private boolean meldrite$branchDecision(LevelReader world, BlockPos pos, Direction excluded,
            Operation<Boolean> original) {
        return original.call(world, pos, excluded)
                && (!(world instanceof Level level) || NativeChorusEvents.branch(level, pos));
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/ChorusPlantBlock;getStateForPlacement(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 1)
    private BlockState meldrite$observePlacement(ChorusPlantBlock plant, BlockGetter world, BlockPos pos,
            Operation<BlockState> original) {
        if (world instanceof Level level) NativeChorusEvents.placementReads(level, pos);
        return original.call(plant, world, pos);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$upwardDecision(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original) {
        return NativeChorusEvents.stem(world, pos, state, flags, true, original);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$branchStem(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original) {
        return NativeChorusEvents.stem(world, pos, state, flags, false, original);
    }

    @WrapMethod(method = "placeGrownFlower", require = 1)
    private void meldrite$grownFlower(Level world, BlockPos pos, int age, Operation<Void> original) {
        NativeChorusEvents.flower(world, pos, false, () -> original.call(world, pos, age));
    }

    @WrapMethod(method = "placeDeadFlower", require = 1)
    private void meldrite$deadFlower(Level world, BlockPos pos, Operation<Void> original) {
        NativeChorusEvents.flower(world, pos, true, () -> original.call(world, pos));
    }

    @WrapOperation(method = {"placeGrownFlower", "placeDeadFlower"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 2)
    private boolean meldrite$flowerState(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original) {
        return NativeChorusEvents.writeFlower(world, pos, state, flags, original);
    }

    @WrapOperation(method = {"placeGrownFlower", "placeDeadFlower"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;levelEvent(ILnet/minecraft/core/BlockPos;I)V"), require = 2)
    private void meldrite$flowerEffect(Level world, int event, BlockPos pos, int data, Operation<Void> original) {
        if (NativeChorusEvents.effect(world, pos)) original.call(world, event, pos, data);
    }
}
