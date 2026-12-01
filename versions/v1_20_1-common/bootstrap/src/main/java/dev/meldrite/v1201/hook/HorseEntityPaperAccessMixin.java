package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Markings;
import net.minecraft.world.entity.animal.horse.Variant;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Horse.class)
public interface HorseEntityPaperAccessMixin {
    @Invoker("setVariantAndMarkings") void meldrite$setVariant(Variant color, Markings marking);
}
