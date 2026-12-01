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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(IceBlock.class)
public abstract class IceFadeEventsMixin {
    @WrapOperation(method = "melt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$melt(Level world, BlockPos pos, BlockState state, Operation<Boolean> original,
            @Local(argsOnly = true) BlockState before,
            @Share("meldrite$iceFade") LocalRef<NativeNaturalBlockEvents.Change> fade,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, state);
        var change = NativeNaturalBlockEvents.fade(world, pos, before, state, 3);
        fade.set(change);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        if (!written || !change.applied()) callback.cancel();
        return written;
    }

    @WrapOperation(method = "melt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 1)
    private boolean meldrite$evaporate(Level world, BlockPos pos, boolean moving, Operation<Boolean> original,
            @Local(argsOnly = true) BlockState before, @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, moving);
        var change = NativeNaturalBlockEvents.fadeRemoval(world, pos, before);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        return NativeNaturalBlockState.remove(world, pos, moving, change.state(), original);
    }

    @WrapOperation(method = "melt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;neighborChanged(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/Block;Lnet/minecraft/core/BlockPos;)V"), require = 1)
    private void meldrite$acceptedNeighbor(Level world, BlockPos pos, Block block, BlockPos source,
            Operation<Void> original,
            @Share("meldrite$iceFade") LocalRef<NativeNaturalBlockEvents.Change> fade) {
        var change = fade.get();
        if (change == null) original.call(world, pos, block, source);
        else if (change.applied()) original.call(world, pos, change.state().getBlock(), source);
    }
}
