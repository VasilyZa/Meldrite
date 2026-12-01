package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.animal.AbstractSchoolingFish;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractSchoolingFish.class)
public interface SchoolingFishEntityPaperAccessMixin {
    @Accessor("leader") AbstractSchoolingFish meldrite$getLeader();
    @Accessor("schoolSize") int meldrite$getGroupSize();
}
