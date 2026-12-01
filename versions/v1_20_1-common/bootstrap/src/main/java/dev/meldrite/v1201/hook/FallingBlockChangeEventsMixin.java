package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Fallable;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FallingBlockEntity.class)
public abstract class FallingBlockChangeEventsMixin {
    @WrapOperation(method = "fall", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private static boolean meldrite$detach(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Local FallingBlockEntity entity,
            @Local(argsOnly = true) BlockState before,
            @Cancellable CallbackInfoReturnable<FallingBlockEntity> callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed, flags);
        BlockState carried = entity.getBlockState();
        var change = NativeEntityBlockEvents.change(entity, world, pos, before, proposed);
        if (!change.unchanged() || entity.getBlockState() != carried) {
            entity.discard();
            callback.setReturnValue(entity);
            return false;
        }
        boolean written = original.call(world, pos, proposed, flags);
        if (!written || !change.applied() || entity.getBlockState() != carried) {
            entity.discard();
            callback.setReturnValue(entity);
        }
        return written;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$land(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Local BlockState before, @Cancellable CallbackInfo callback,
            @Share("meldrite$landing") LocalRef<NativeNaturalBlockState.Watch> landing,
            @Share("meldrite$landedBlockEntity") LocalRef<BlockEntity> blockEntity) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, proposed, flags);
        var entity = (FallingBlockEntity) (Object) this;
        var change = NativeEntityBlockEvents.change(entity, world, pos, before, proposed);
        if (!change.unchanged() || entity.getBlockState() != proposed) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, proposed, flags);
        if (written && (!change.applied() || entity.getBlockState() != proposed)) {
            entity.discard();
            callback.cancel();
        } else if (written) {
            landing.set(change.observation());
            blockEntity.set(world.getBlockEntity(pos));
        }
        return written;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/Fallable;onLand(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/item/FallingBlockEntity;)V"), require = 1)
    private void meldrite$landCallback(Fallable block, Level world, BlockPos pos, BlockState placed,
            BlockState replaced, FallingBlockEntity entity, Operation<Void> original,
            @Share("meldrite$landing") LocalRef<NativeNaturalBlockState.Watch> landing,
            @Share("meldrite$landedBlockEntity") LocalRef<BlockEntity> blockEntity,
            @Cancellable CallbackInfo callback) {
        original.call(block, world, pos, placed, replaced, entity);
        var watch = landing.get();
        if (watch != null && (entity.level() != world || entity.getBlockState() != placed
                || !watch.applied(placed) || world.getBlockEntity(pos) != blockEntity.get())) {
            callback.cancel();
        }
    }
}
