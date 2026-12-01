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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FarmBlock.class)
public abstract class FarmlandEventsMixin {
    @WrapOperation(method = "randomTick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ServerLevel;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"),
            require = 2)
    private boolean meldrite$moisture(ServerLevel world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Local(argsOnly = true) BlockState before) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed, flags);
        var change = NativeNaturalBlockEvents.moisture(world, pos, before, proposed, flags);
        return change.unchanged() && original.call(world, pos, change.state(), flags);
    }

    @WrapOperation(method = "turnToDirt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/FarmBlock;pushEntitiesUp(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"), require = 1)
    private static BlockState meldrite$beforeDisplacement(BlockState before, BlockState proposed,
            net.minecraft.world.level.LevelAccessor accessor, BlockPos pos, Operation<BlockState> original,
            @Share("meldrite$farmlandFade") LocalRef<NativeNaturalBlockEvents.Change> fade,
            @Cancellable CallbackInfo callback) {
        if (!(accessor instanceof Level world) || !NativeNaturalBlockEvents.enabled(world)) {
            return original.call(before, proposed, accessor, pos);
        }
        var change = NativeNaturalBlockEvents.fade(world, pos, before, proposed, 3);
        fade.set(change);
        if (!change.unchanged()) {
            callback.cancel();
            return proposed;
        }
        return original.call(before, change.state(), accessor, pos);
    }

    @WrapOperation(method = "turnToDirt", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private static boolean meldrite$commit(Level world, BlockPos pos, BlockState proposed,
            Operation<Boolean> original,
            @Share("meldrite$farmlandFade") LocalRef<NativeNaturalBlockEvents.Change> fade,
            @Cancellable CallbackInfo callback) {
        var change = fade.get();
        if (change == null) return original.call(world, pos, proposed);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, change.state());
        if (!written || !change.applied()) callback.cancel();
        return written;
    }
}
