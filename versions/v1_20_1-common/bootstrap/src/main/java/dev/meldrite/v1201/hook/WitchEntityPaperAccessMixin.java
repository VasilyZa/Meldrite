package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.monster.Witch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Witch.class)
public interface WitchEntityPaperAccessMixin {
    @Accessor("usingTime") int meldrite$getDrinkTimeLeft();
    @Accessor("usingTime") void meldrite$setDrinkTimeLeft(int ticks);
    @Accessor("SPEED_MODIFIER_DRINKING") static AttributeModifier meldrite$drinkingSpeedPenalty() { throw new AssertionError(); }
}
