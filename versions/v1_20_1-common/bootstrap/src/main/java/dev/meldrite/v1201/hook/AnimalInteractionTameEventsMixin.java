package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeAnimalTaming;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({Wolf.class, Cat.class, Parrot.class, Ocelot.class})
public abstract class AnimalInteractionTameEventsMixin {
    @WrapMethod(method = "mobInteract", require = 1)
    private InteractionResult meldrite$tameInteraction(Player player, InteractionHand hand, Operation<InteractionResult> original) {
        return NativeAnimalTaming.attempt((Animal) (Object) this, false,
                () -> original.call(player, hand), InteractionResult.PASS);
    }
}
