package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.GlowSquid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(GlowSquid.class)
public interface GlowSquidEntityPaperAccessMixin {
    @Invoker("setDarkTicks") void meldrite$setDarkTicksRemaining(int ticks);
}
