package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.projectile.EyeOfEnder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(EyeOfEnder.class)
public interface EyeOfEnderEntityPaperAccessMixin {
    @Accessor("tx") double meldrite$getTargetX();
    @Accessor("tx") void meldrite$setTargetX(double value);
    @Accessor("ty") double meldrite$getTargetY();
    @Accessor("ty") void meldrite$setTargetY(double value);
    @Accessor("tz") double meldrite$getTargetZ();
    @Accessor("tz") void meldrite$setTargetZ(double value);
    @Accessor("life") int meldrite$getLifespan();
    @Accessor("life") void meldrite$setLifespan(int value);
    @Accessor("surviveAfterDeath") boolean meldrite$getDropsItem();
    @Accessor("surviveAfterDeath") void meldrite$setDropsItem(boolean value);
}
