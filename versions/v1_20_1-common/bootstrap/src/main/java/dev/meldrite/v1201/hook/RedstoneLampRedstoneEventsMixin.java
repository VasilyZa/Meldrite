package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeRedstoneEvents;
import dev.meldrite.v1201.compat.NativeRedstoneState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RedstoneLampBlock.class)
public abstract class RedstoneLampRedstoneEventsMixin {
    @Inject(method = "neighborChanged", at = @At("HEAD"), require = 1)
    private void meldrite$neighborThread(BlockState state, Level world, BlockPos pos, Block neighbor,
            BlockPos neighborPos, boolean moving, CallbackInfo callback) {
        NativeRedstoneState.requireThread(world);
    }

    @Inject(method = "tick", at = @At("HEAD"), require = 1)
    private void meldrite$tickThread(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            CallbackInfo callback) {
        NativeRedstoneState.requireThread(world);
    }

    @WrapOperation(method = "neighborChanged", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$light(Level world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.binary(world, pos, before, state, RedstoneLampBlock.LIT, true);
        boolean written = NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$extinguish(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfo callback) {
        if (!NativeRedstoneEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeRedstoneEvents.binary(world, pos, before, state, RedstoneLampBlock.LIT, true);
        boolean written = NativeRedstoneEvents.commit(world, pos, state, flags, change, original);
        if (!written) callback.cancel();
        return written;
    }
}
