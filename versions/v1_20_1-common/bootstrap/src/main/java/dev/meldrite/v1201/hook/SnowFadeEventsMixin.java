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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SnowLayerBlock.class)
public abstract class SnowFadeEventsMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/SnowLayerBlock;dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V"), require = 1)
    private void meldrite$beforeDrops(BlockState state, Level world, BlockPos pos, Operation<Void> original,
            @Share("meldrite$snowFade") LocalRef<NativeNaturalBlockEvents.Change> fade,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(state, world, pos);
            return;
        }
        var change = NativeNaturalBlockEvents.fadeRemoval(world, pos, state);
        fade.set(change);
        if (!change.unchanged()) {
            callback.cancel();
            return;
        }
        original.call(state, world, pos);
    }

    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 1)
    private boolean meldrite$commit(ServerLevel world, BlockPos pos, boolean moving, Operation<Boolean> original,
            @Local(argsOnly = true) BlockState before,
            @Share("meldrite$snowFade") LocalRef<NativeNaturalBlockEvents.Change> fade,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, moving);
        var change = fade.get();
        if (change == null) change = NativeNaturalBlockEvents.fadeRemoval(world, pos, before);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        return NativeNaturalBlockState.remove(world, pos, moving, change.state(), original);
    }
}
