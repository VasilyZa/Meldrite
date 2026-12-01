package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.TropicalFish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(TropicalFish.class)
public interface TropicalFishEntityPaperAccessMixin {
    @Invoker("setPackedVariant") void meldrite$setVariant(int variant);
}
