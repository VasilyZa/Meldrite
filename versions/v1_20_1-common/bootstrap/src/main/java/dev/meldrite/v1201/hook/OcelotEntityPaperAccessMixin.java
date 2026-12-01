package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.Ocelot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Ocelot.class)
public interface OcelotEntityPaperAccessMixin {
    @Invoker("isTrusting") boolean meldrite$isTrusting();
    @Invoker("setTrusting") void meldrite$setTrusting(boolean value);
}
