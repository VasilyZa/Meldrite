package dev.meldrite.v1201.hook;

import net.minecraft.world.entity.monster.SpellcasterIllager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(SpellcasterIllager.class)
public interface SpellcastingIllagerPaperAccessMixin {
    @Invoker("getCurrentSpell") SpellcasterIllager.IllagerSpell meldrite$getSpell();
}
