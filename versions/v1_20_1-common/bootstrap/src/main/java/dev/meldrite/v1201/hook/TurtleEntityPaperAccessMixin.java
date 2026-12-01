package dev.meldrite.v1201.hook;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Turtle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Turtle.class)
public interface TurtleEntityPaperAccessMixin {
    @Invoker("getHomePos") BlockPos meldrite$home();
    @Invoker("setHasEgg") void meldrite$hasEgg(boolean value);
    @Invoker("isGoingHome") boolean meldrite$isGoingHome();
}
