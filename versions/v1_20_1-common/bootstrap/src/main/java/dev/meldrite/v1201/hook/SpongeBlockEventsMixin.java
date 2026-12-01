package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeSpongeEvents;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SpongeBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SpongeBlock.class)
public abstract class SpongeBlockEventsMixin {
    @WrapMethod(method = "tryAbsorbWater", require = 1)
    private void meldrite$absorbScope(Level world, BlockPos pos, Operation<Void> original) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(world, pos);
            return;
        }
        try (var scope = NativeSpongeEvents.begin((SpongeBlock) (Object) this, (ServerLevel) world, pos)) {
            if (scope.entered()) original.call(world, pos);
        }
    }

    @WrapOperation(method = "tryAbsorbWater", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/SpongeBlock;removeWaterBreadthFirstSearch(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private boolean meldrite$absorbDecision(SpongeBlock sponge, Level world, BlockPos pos, Operation<Boolean> original) {
        return NativeSpongeEvents.absorb(sponge, world, pos, original);
    }

    @WrapOperation(method = "removeWaterBreadthFirstSearch", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;breadthFirstTraversal(Lnet/minecraft/core/BlockPos;IILjava/util/function/BiConsumer;Ljava/util/function/Predicate;)I"), require = 1)
    private int meldrite$nativeTraversal(BlockPos pos, int depth, int count,
            BiConsumer<BlockPos, Consumer<BlockPos>> neighbors, Predicate<BlockPos> predicate, Operation<Integer> original) {
        return NativeSpongeEvents.traverse(pos, depth, count, neighbors, predicate, original);
    }

    @WrapOperation(method = "tryAbsorbWater", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$wetCommit(Level world, BlockPos pos, BlockState state, int flags, Operation<Boolean> original) {
        return NativeSpongeEvents.wet(world, pos, state, flags, original);
    }

    @WrapOperation(method = "tryAbsorbWater", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;levelEvent(ILnet/minecraft/core/BlockPos;I)V"), require = 1)
    private void meldrite$wetEffect(Level world, int event, BlockPos pos, int data, Operation<Void> original) {
        if (NativeSpongeEvents.wetEffect(world, pos)) original.call(world, event, pos, data);
    }
}
