package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.Vex;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Vex.class)
public interface VexEntityPaperAccessMixin {
    @Accessor("hasLimitedLife") boolean meldrite$hasLimitedLife();
    @Accessor("hasLimitedLife") void meldrite$setLimitedLife(boolean value);
    @Accessor("limitedLifeTicks") int meldrite$getLifeTicks();
    @Accessor("limitedLifeTicks") void meldrite$setLifeTicks(int ticks);
}
