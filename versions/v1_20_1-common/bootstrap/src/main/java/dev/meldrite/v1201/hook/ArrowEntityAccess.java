package dev.meldrite.v1201.hook;

import java.util.Set;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.alchemy.Potion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Arrow.class)
public interface ArrowEntityAccess {
    @Accessor("potion") Potion meldrite$getPotion();
    @Accessor("potion") void meldrite$setPotion(Potion value);
    @Accessor("effects") Set<MobEffectInstance> meldrite$getEffects();
    @Invoker("updateColor") void meldrite$initColor();
    @Invoker("setFixedColor") void meldrite$setNativeColor(int color);
}
