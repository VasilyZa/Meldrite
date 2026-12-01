package dev.meldrite.v1201.hook;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.animal.MushroomCow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(MushroomCow.class)
public interface MooshroomEntityPaperAccessMixin {
    @Accessor("effect") MobEffect meldrite$effect();
    @Accessor("effect") void meldrite$effect(MobEffect effect);
    @Accessor("effectDuration") int meldrite$duration();
    @Accessor("effectDuration") void meldrite$duration(int ticks);
}
