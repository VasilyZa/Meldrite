package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.Ghast;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Ghast.class)
public interface GhastEntityPaperAccessMixin {
    @Accessor("explosionPower") int meldrite$getFireballStrength();
    @Accessor("explosionPower") void meldrite$setFireballStrength(int value);
}
