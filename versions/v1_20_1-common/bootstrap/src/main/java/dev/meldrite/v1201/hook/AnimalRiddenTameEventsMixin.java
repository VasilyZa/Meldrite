package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeAnimalTaming;
import net.minecraft.world.entity.ai.goal.RunAroundLikeCrazyGoal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(RunAroundLikeCrazyGoal.class)
public abstract class AnimalRiddenTameEventsMixin {
    @Shadow @Final private AbstractHorse horse;

    @WrapMethod(method = "tick", require = 1)
    private void meldrite$riddenAttempt(Operation<Void> original) {
        NativeAnimalTaming.attempt(horse, true, () -> {
            original.call();
            return true;
        }, false);
    }
}
