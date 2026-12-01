package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.MoveToBlockGoal;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.animal.Fox$FoxEatBerriesGoal")
public abstract class FoxBerryEventsMixin extends MoveToBlockGoal {
    @Unique private Fox meldrite$fox;

    protected FoxBerryEventsMixin(PathfinderMob mob, double speed, int range) {
        super(mob, speed, range);
    }

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void meldrite$owner(CallbackInfo callback, @Local(argsOnly = true) Fox owner) {
        meldrite$fox = owner;
    }

    @Inject(method = "pickSweetBerries", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$beforeHarvest(BlockState before, CallbackInfo callback,
            @Share("meldrite$foxHarvest") LocalRef<NativeEntityBlockEvents.Change> decision) {
        Level world = meldrite$fox.level();
        if (!NativeNaturalBlockEvents.enabled(world)) return;
        var change = NativeEntityBlockEvents.change(meldrite$fox, world, blockPos, before,
                before.setValue(SweetBerryBushBlock.AGE, 1));
        decision.set(change);
        if (!change.unchanged()) callback.cancel();
    }

    @WrapOperation(method = "pickSweetBerries", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;I)Z"), require = 1)
    private boolean meldrite$harvest(Level world, BlockPos pos, BlockState proposed, int flags,
            Operation<Boolean> original,
            @Share("meldrite$foxHarvest") LocalRef<NativeEntityBlockEvents.Change> decision) {
        var change = decision.get();
        return (change == null || change.unchanged()) && original.call(world, pos, proposed, flags);
    }
}
