package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.EatBlockGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EatBlockGoal.class)
public abstract class EatBlockEventsMixin {
    @Shadow @Final private Mob mob;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;destroyBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 1)
    private boolean meldrite$eatGrass(Level world, BlockPos pos, boolean drops, Operation<Boolean> original) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, drops);
        var change = NativeEntityBlockEvents.change(mob, world, pos, null, Blocks.AIR.defaultBlockState());
        return change.unchanged() && original.call(world, pos, drops);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;levelEvent(ILnet/minecraft/core/BlockPos;I)V"), require = 1)
    private void meldrite$beforeDirtEffect(Level world, int event, BlockPos pos, int data, Operation<Void> original,
            @Share("meldrite$eatDirt") LocalRef<NativeEntityBlockEvents.Change> decision,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(world, event, pos, data);
            return;
        }
        BlockState before = world.getBlockState(pos);
        if (!before.is(Blocks.GRASS_BLOCK)) {
            callback.cancel();
            return;
        }
        var change = NativeEntityBlockEvents.change(mob, world, pos,
                before, Blocks.DIRT.defaultBlockState());
        decision.set(change);
        if (change.unchanged()) original.call(world, event, pos, data);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$eatDirt(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original,
            @Share("meldrite$eatDirt") LocalRef<NativeEntityBlockEvents.Change> decision) {
        var change = decision.get();
        return (change == null || change.unchanged()) && original.call(world, pos, proposed, flags);
    }
}
