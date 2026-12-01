package dev.meldrite.v1201.forge.hook;

import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FireBlock.class)
public abstract class FireBlockBurnFireEventsMixin {
    // Forge's extra face argument points from the fuel block back to the fire.
    @Inject(method = "tryCatchFire", remap = false, at = @At(value = "INVOKE", ordinal = 1, remap = true,
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
            cancellable = true, require = 1)
    private void meldrite$beforeCaughtFire(Level world, BlockPos pos, int chance, RandomSource random, int age,
            Direction face, CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.allowBurn(world, pos, pos.relative(face))) callback.cancel();
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", shift = At.Shift.AFTER, remap = false,
            target = "Lnet/minecraft/world/level/block/FireBlock;tryCatchFire(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;ILnet/minecraft/core/Direction;)V"),
            cancellable = true, require = 6)
    private void meldrite$recheckFireSource(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            CallbackInfo callback) {
        if (NativeNaturalBlockEvents.enabled(world) && !NativeNaturalBlockState.fireCurrent(world)) callback.cancel();
    }
}
