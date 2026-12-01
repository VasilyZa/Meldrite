package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeAnimalBreeding;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Panda;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({Animal.class, Panda.class})
public abstract class AnimalFeedingEventsMixin {
    @WrapMethod(method = "mobInteract", require = 1)
    private InteractionResult meldrite$feeding(Player player, InteractionHand hand, Operation<InteractionResult> original) {
        return NativeAnimalBreeding.feeding((Animal) (Object) this, player, player.getItemInHand(hand),
                () -> original.call(player, hand));
    }
}
