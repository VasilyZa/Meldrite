package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeAnimalTaming;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.goal.RunAroundLikeCrazyGoal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RunAroundLikeCrazyGoal.class)
public abstract class HorseRiddenTameEventsMixin {
    @Shadow @Final private AbstractHorse horse;

    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextInt(I)I", ordinal = 1), require = 1)
    private int meldrite$tameDecision(RandomSource random, int bound, Operation<Integer> original,
            @Local Entity rider, @Local(ordinal = 0) int temper, @Cancellable CallbackInfo callback) {
        int roll = original.call(random, bound);
        if (roll >= temper) return roll;
        boolean allowed = NativeAnimalTaming.allow(horse, (Player) rider);
        if (NativeAnimalTaming.interrupted(horse, (Player) rider)) callback.cancel();
        if (allowed) return roll;
        // The caller tests roll < temper and otherwise runs its native failed-tame branch.
        return temper;
    }
}
