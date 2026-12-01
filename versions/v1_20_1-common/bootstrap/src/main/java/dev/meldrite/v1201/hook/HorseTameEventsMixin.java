package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeAnimalTaming;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(AbstractHorse.class)
public abstract class HorseTameEventsMixin {
    @WrapMethod(method = "tameWithName", require = 1)
    private boolean meldrite$tame(Player player, Operation<Boolean> original) {
        return NativeAnimalTaming.tame((AbstractHorse) (Object) this, player, () -> original.call(player), false);
    }
}
