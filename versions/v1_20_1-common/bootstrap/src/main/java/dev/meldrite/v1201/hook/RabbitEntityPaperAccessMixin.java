package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.Rabbit;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Rabbit.class)
public interface RabbitEntityPaperAccessMixin {
    @Accessor("moreCarrotTicks") int meldrite$carrotTicks();
    @Accessor("moreCarrotTicks") void meldrite$carrotTicks(int ticks);
}
