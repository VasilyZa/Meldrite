package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.SnowGolem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SnowGolem.class)
public abstract class SnowGolemFormEventsMixin {
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;setBlockAndUpdate(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)Z"), require = 1)
    private boolean meldrite$formSnow(Level world, BlockPos pos, BlockState proposed, Operation<Boolean> original,
            @Share("meldrite$snowForm") LocalRef<NativeEntityBlockEvents.Change> decision) {
        if (!NativeNaturalBlockEvents.enabled(world)) {
            decision.set(null);
            return original.call(world, pos, proposed);
        }
        var change = NativeEntityBlockEvents.form((SnowGolem) (Object) this, world, pos, proposed, 3);
        decision.set(change);
        return change.unchanged() && original.call(world, pos, change.state());
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;gameEvent(Lnet/minecraft/world/level/gameevent/GameEvent;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/gameevent/GameEvent$Context;)V"), require = 1)
    private void meldrite$snowEffect(Level world, GameEvent event, BlockPos pos, GameEvent.Context context,
            Operation<Void> original,
            @Share("meldrite$snowForm") LocalRef<NativeEntityBlockEvents.Change> decision) {
        var change = decision.get();
        if (change == null) original.call(world, event, pos, context);
        else if (change.applied()) original.call(world, event, pos,
                GameEvent.Context.of((SnowGolem) (Object) this, change.state()));
    }
}
