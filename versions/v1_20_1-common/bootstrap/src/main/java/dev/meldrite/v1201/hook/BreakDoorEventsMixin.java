package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeEntityBlockEvents;
import dev.meldrite.v1201.compat.NativeNaturalBlockEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.DoorInteractGoal;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BreakDoorGoal.class)
public abstract class BreakDoorEventsMixin extends DoorInteractGoal {
    protected BreakDoorEventsMixin(Mob mob) {
        super(mob);
    }

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/Level;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"), require = 1)
    private boolean meldrite$break(Level world, BlockPos pos, boolean moving, Operation<Boolean> original,
            @Cancellable CallbackInfo callback) {
        if (!NativeNaturalBlockEvents.enabled(world)) return original.call(world, pos, moving);
        var change = NativeEntityBlockEvents.breakDoor(mob, world, pos, world.getFluidState(pos).createLegacyBlock());
        if (!change.unchanged()) {
            start();
            callback.cancel();
            return false;
        }
        boolean written = original.call(world, pos, moving);
        if (!written || !change.applied()) callback.cancel();
        return written;
    }
}
