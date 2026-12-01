package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.Ravager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Ravager.class)
public interface RavagerEntityPaperAccessMixin {
    @Accessor("attackTick") void meldrite$setAttackTicks(int ticks);
    @Accessor("stunnedTick") void meldrite$setStunTicks(int ticks);
    @Accessor("roarTick") void meldrite$setRoarTicks(int ticks);
}
