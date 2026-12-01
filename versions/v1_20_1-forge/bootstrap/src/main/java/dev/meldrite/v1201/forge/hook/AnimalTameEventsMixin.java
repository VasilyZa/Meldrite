package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
import dev.meldrite.v1201.compat.NativeAnimalTaming;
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
            target = "Lnet/minecraftforge/event/ForgeEventFactory;onAnimalTame(Lnet/minecraft/world/entity/animal/Animal;Lnet/minecraft/world/entity/player/Player;)Z",
            remap = false), require = 1)
    private boolean meldrite$tameDecision(Animal animal, Player player, Operation<Boolean> original,
            @Cancellable CallbackInfoReturnable<InteractionResult> callback) {
        boolean veto = original.call(animal, player);
        boolean rejected = veto || !NativeAnimalTaming.allow(animal, player);
        if (NativeAnimalTaming.interrupted(animal, player)) callback.setReturnValue(InteractionResult.PASS);
        return rejected;
    }
}
