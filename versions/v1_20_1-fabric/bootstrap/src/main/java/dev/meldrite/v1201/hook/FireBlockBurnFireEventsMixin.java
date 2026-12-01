package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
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
    @Inject(method = "checkBurnOut", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"),
            cancellable = true, require = 1)
    private void meldrite$beforeBurn(Level world, BlockPos pos, int chance, RandomSource random, int age,
            CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.allowBurn(world, pos, NativeNaturalBlockState.fireSource(world))) {
            callback.cancel();
        }
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/world/level/block/FireBlock;checkBurnOut(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;ILnet/minecraft/util/RandomSource;I)V"),
            cancellable = true, require = 6)
    private void meldrite$recheckFireSource(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            CallbackInfo callback) {
        if (NativeNaturalBlockEvents.enabled(world) && !NativeNaturalBlockState.fireCurrent(world)) callback.cancel();
    }
}
