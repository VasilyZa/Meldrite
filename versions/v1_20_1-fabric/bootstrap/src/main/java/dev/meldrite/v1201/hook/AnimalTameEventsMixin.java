package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeAnimalTaming;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({Wolf.class, Cat.class, Parrot.class, Ocelot.class})
public abstract class AnimalTameEventsMixin {
    @WrapOperation(method = "mobInteract", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/util/RandomSource;nextInt(I)I"), require = 1)
    private int meldrite$tameDecision(RandomSource random, int bound, Operation<Integer> original,
            Player player, InteractionHand hand, @Cancellable CallbackInfoReturnable<InteractionResult> callback) {
        int roll = original.call(random, bound);
        if (roll != 0) return roll;
        Animal animal = (Animal) (Object) this;
        boolean allowed = NativeAnimalTaming.allow(animal, player);
        if (NativeAnimalTaming.interrupted(animal, player)) callback.setReturnValue(InteractionResult.PASS);
        return allowed ? roll : 1;
    }
}
