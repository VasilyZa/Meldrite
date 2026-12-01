package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.Phantom;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Phantom.class)
public interface PhantomEntityPaperAccessMixin {
    @Invoker("setPhantomSize") void meldrite$setPhantomSize(int size);
    @Invoker("getPhantomSize") int meldrite$getPhantomSize();
}
