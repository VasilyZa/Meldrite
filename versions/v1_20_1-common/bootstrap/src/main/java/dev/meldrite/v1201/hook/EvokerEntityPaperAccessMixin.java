package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Evoker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Evoker.class)
public interface EvokerEntityPaperAccessMixin {
    @Invoker("getWololoTarget") Sheep meldrite$getWololoTarget();
    @Invoker("setWololoTarget") void meldrite$setWololoTarget(Sheep sheep);
}
