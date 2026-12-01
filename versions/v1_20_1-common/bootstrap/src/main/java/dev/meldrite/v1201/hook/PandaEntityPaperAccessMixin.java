package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.Panda;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Panda.class)
public interface PandaEntityPaperAccessMixin {
    @Invoker("getEatCounter") int meldrite$eatingTicks();
    @Invoker("setEatCounter") void meldrite$eatingTicks(int ticks);
}
