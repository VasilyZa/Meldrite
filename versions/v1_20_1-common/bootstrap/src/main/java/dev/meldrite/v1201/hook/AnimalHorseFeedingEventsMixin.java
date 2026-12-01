package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeAnimalBreeding;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.animal.horse.Llama;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;

@Mixin({AbstractHorse.class, Llama.class, Camel.class})
public abstract class AnimalHorseFeedingEventsMixin {
    @WrapMethod(method = "handleEating", require = 1)
    private boolean meldrite$feeding(Player player, ItemStack item, Operation<Boolean> original) {
        return NativeAnimalBreeding.feeding((Animal) (Object) this, player, item, () -> original.call(player, item));
    }
}
