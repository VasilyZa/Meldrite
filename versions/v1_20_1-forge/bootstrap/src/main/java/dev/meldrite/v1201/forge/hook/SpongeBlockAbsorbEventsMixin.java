package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeSpongeEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.SpongeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps Forge's hydration decision inside its original traversal predicate. */
@Mixin(SpongeBlock.class)
public abstract class SpongeBlockAbsorbEventsMixin {
    @WrapOperation(method = "lambda$removeWaterBreadthFirstSearch$1", remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 1)
    private static BlockState meldrite$spongeState(Level world, BlockPos pos, Operation<BlockState> original) {
        return NativeSpongeEvents.state(world, pos, original);
    }

    @WrapOperation(method = "lambda$removeWaterBreadthFirstSearch$1", remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/Level;getFluidState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/material/FluidState;"), require = 1)
    private static FluidState meldrite$spongeFluid(Level world, BlockPos pos, Operation<FluidState> original) {
        return NativeSpongeEvents.fluid(world, pos, original);
    }

    @WrapOperation(method = "lambda$removeWaterBreadthFirstSearch$1", remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/Level;getBlockEntity(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/entity/BlockEntity;"), require = 1)
    private static BlockEntity meldrite$spongeEntity(Level world, BlockPos pos, Operation<BlockEntity> original) {
        return NativeSpongeEvents.entity(world, pos, original);
    }

    @WrapOperation(method = "lambda$removeWaterBreadthFirstSearch$1", remap = false,
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/minecraft/world/level/block/state/BlockState;canBeHydrated(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/material/FluidState;Lnet/minecraft/core/BlockPos;)Z"), require = 1)
    private static boolean meldrite$spongeHydration(BlockState sponge, BlockGetter world, BlockPos source,
            FluidState fluid, BlockPos target, Operation<Boolean> original) {
        BlockGetter view = world instanceof LevelAccessor accessor ? NativeSpongeEvents.view(accessor) : world;
        return original.call(sponge, view, source, fluid, target);
    }

    @WrapOperation(method = "lambda$removeWaterBreadthFirstSearch$1", remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/block/BucketPickup;pickupBlock(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Lnet/minecraft/world/item/ItemStack;"), require = 1)
    private static ItemStack meldrite$spongePickup(BucketPickup pickup, LevelAccessor world, BlockPos pos,
            BlockState state, Operation<ItemStack> original) {
        return NativeSpongeEvents.pickup(pickup, world, pos, state, original);
    }

    @WrapOperation(method = "lambda$removeWaterBreadthFirstSearch$1", remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 2)
    private static boolean meldrite$spongeWrite(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original) {
        return NativeSpongeEvents.write(world, pos, state, flags, original);
    }

    @WrapOperation(method = "lambda$removeWaterBreadthFirstSearch$1", remap = false,
            at = @At(value = "INVOKE", remap = true,
                    target = "Lnet/minecraft/world/level/block/SpongeBlock;dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)V"), require = 1)
    private static void meldrite$spongeDrops(BlockState state, LevelAccessor world, BlockPos pos, BlockEntity entity,
            Operation<Void> original) {
        NativeSpongeEvents.drops(state, world, pos, entity, original);
    }
}
