package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.RandomStrollGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.monster.Silverfish$SilverfishMergeWithStoneGoal")
public abstract class SilverfishMergeEventsMixin extends RandomStrollGoal {
    protected SilverfishMergeEventsMixin(PathfinderMob mob, double speed) {
        super(mob, speed);
    }

    @WrapOperation(method = "start", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LevelAccessor;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$merge(LevelAccessor accessor, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original, @Local BlockState before, @Cancellable CallbackInfo callback) {
        if (!(accessor instanceof Level world) || !NativeNaturalBlockEvents.enabled(world)) {
            return original.call(accessor, pos, proposed, flags);
        }
        var change = NativeEntityBlockEvents.change(mob, world, pos, before, proposed);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(accessor, pos, proposed, flags);
        if (!written || !change.applied()) callback.cancel();
        return written;
    }
}
