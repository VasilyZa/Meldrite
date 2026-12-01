package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.animal.Bee;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.world.entity.animal.Bee$BeeGrowCropGoal")
public abstract class BeeCropEventsMixin {
    @Unique private Bee meldrite$bee;

    @Inject(method = "<init>", at = @At("RETURN"), require = 1)
    private void meldrite$owner(CallbackInfo callback, @Local(argsOnly = true) Bee owner) {
        meldrite$bee = owner;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;levelEvent(ILnet/minecraft/core/BlockPos;I)V"), require = 1)
    private void meldrite$beforeGrowth(Level world, int event, BlockPos pos, int data, Operation<Void> original,
            @Local(ordinal = 0) BlockState before, @Local(ordinal = 1) BlockState proposed,
            @Share("meldrite$beeGrowth") LocalRef<NativeEntityBlockEvents.Change> decision,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            original.call(world, event, pos, data);
            return;
        }
        var change = NativeEntityBlockEvents.change(meldrite$bee, world, pos, before, proposed);
        decision.set(change);
        if (!change.unchanged()) callback.cancel();
        else original.call(world, event, pos, data);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$grow(Level world, BlockPos pos, BlockState proposed, Operation<Boolean> original,
            @Share("meldrite$beeGrowth") LocalRef<NativeEntityBlockEvents.Change> decision,
            @Cancellable CallbackInfo callback) {
        var change = decision.get();
        if (change == null) return original.call(world, pos, proposed);
        if (!change.unchanged()) {
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, proposed);
        if (!written || !change.applied()) callback.cancel();
        return written;
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/block/BonemealableBlock;performBonemeal(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V"), require = 1)
    private void meldrite$growBerries(BonemealableBlock block, ServerLevel world, RandomSource random,
            BlockPos pos, BlockState before, Operation<Void> original) {
        if (NativeNaturalBlockEvents.enabled(world)) {
            var change = NativeEntityBlockEvents.change(meldrite$bee, world, pos, before,
                    before.setValue(CaveVines.BERRIES, true));
            if (!change.unchanged()) return;
        }
        original.call(block, world, random, pos, before);
    }
}
