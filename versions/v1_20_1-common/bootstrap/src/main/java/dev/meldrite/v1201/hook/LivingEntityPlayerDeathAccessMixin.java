package dev.meldrite.v1201.hook;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface LivingEntityPlayerDeathAccessMixin {
    @Invoker("dropAllDeathLoot")
    void meldrite$generatePlayerDeathLoot(DamageSource source);
}
