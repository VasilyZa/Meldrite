package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.EnderMan;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(EnderMan.class)
public interface EndermanEntityPaperAccessMixin {
    @Invoker("teleport") boolean meldrite$teleportRandomly();
    @Invoker("teleportTowards") boolean meldrite$teleportTo(Entity entity);
}
