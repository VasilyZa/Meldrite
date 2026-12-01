package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.Zoglin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Zoglin.class)
public interface ZoglinEntityPaperAccessMixin {
    @Accessor("DATA_BABY_ID") static net.minecraft.network.syncher.EntityDataAccessor<Boolean> meldrite$baby() { throw new AssertionError(); }
}
