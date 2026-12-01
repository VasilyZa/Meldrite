package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({CropBlock.class, CocoaBlock.class, NetherWartBlock.class, SweetBerryBushBlock.class})
public abstract class CropGrowthEventsMixin {
    @Inject(method = "randomTick", at = @At("HEAD"), require = 1)
    private void meldrite$capture(BlockState state, ServerLevel world, BlockPos pos, RandomSource random,
            CallbackInfo callback, @Share("meldrite$beforeGrowth") LocalRef<BlockState> before) {
        before.set(state);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$grow(ServerLevel world, BlockPos pos, BlockState state, int flags,
            Operation<Boolean> original, @Share("meldrite$beforeGrowth") LocalRef<BlockState> before,
            @Local(argsOnly = true) LocalRef<BlockState> parameter,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state, flags);
        var change = NativeNaturalBlockEvents.grow(world, pos, before.get(), state, flags);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state(), flags);
        if (!written || !change.applied()) callback.cancel();
        // Nether wart rewrites its state argument before Forge's growth-post hook.
        if (parameter.get() != before.get()) parameter.set(change.state());
        return written;
    }
}
