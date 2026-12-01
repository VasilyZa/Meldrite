package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeAnimalTaming;
import net.minecraft.world.entity.ai.goal.RunAroundLikeCrazyGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(RunAroundLikeCrazyGoal.class)
public abstract class HorseRiddenTameEventsMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onAnimalTame(Lnet/minecraft/world/entity/animal/Animal;Lnet/minecraft/world/entity/player/Player;)Z",
            remap = false), require = 1)
    private boolean meldrite$tameDecision(Animal animal, Player player, Operation<Boolean> original,
            @Cancellable CallbackInfo callback) {
        boolean veto = original.call(animal, player);
        boolean rejected = veto || !NativeAnimalTaming.allow(animal, player);
        if (NativeAnimalTaming.interrupted(animal, player)) callback.cancel();
        return rejected;
    }
}
