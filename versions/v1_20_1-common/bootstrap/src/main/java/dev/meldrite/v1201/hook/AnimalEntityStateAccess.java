package dev.meldrite.v1201.hook;

import java.util.UUID;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Animal.class)
public interface AnimalEntityStateAccess {
    @Accessor("loveCause") UUID meldrite$getLoveCause();
    @Accessor("loveCause") void meldrite$setLoveCause(UUID uuid);
}
