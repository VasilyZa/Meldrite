package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.horse.SkeletonHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(SkeletonHorse.class)
public interface SkeletonHorseEntityPaperAccessMixin {
    @Accessor("trapTime") int meldrite$getTrapTime();
    @Accessor("trapTime") void meldrite$setTrapTime(int value);
}
