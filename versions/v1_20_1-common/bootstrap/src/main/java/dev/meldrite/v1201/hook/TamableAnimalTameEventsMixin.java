package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeAnimalTaming;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(TamableAnimal.class)
public abstract class TamableAnimalTameEventsMixin {
    @WrapMethod(method = "tame", require = 1)
    private void meldrite$tame(Player player, Operation<Void> original) {
        NativeAnimalTaming.tame((TamableAnimal) (Object) this, player, () -> {
            original.call(player);
            return true;
        }, false);
    }
}
