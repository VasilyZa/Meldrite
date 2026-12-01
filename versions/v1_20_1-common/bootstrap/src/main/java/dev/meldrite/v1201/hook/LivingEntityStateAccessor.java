package dev.meldrite.v1201.hook;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(LivingEntity.class)
public interface LivingEntityStateAccessor {
    @Accessor("lastHurt") float meldrite$getLastDamage();
    @Accessor("lastHurt") void meldrite$setLastDamage(float damage);
    @Accessor("noActionTime") int meldrite$getDespawnCounter();
    @Accessor("noActionTime") void meldrite$setDespawnCounter(int ticks);
    @Accessor("lastHurtByPlayer") Player meldrite$getAttackingPlayer();
    @Accessor("lastHurtByPlayer") void meldrite$setAttackingPlayer(Player player);
    @Accessor("jumping") boolean meldrite$isJumping();
    @Invoker("getHurtSound") SoundEvent meldrite$getHurtSound(DamageSource source);
    @Invoker("getDeathSound") SoundEvent meldrite$getDeathSound();
    @Invoker("getFallDamageSound") SoundEvent meldrite$getFallSound(int fallHeight);
    @Invoker("getDrinkingSound") SoundEvent meldrite$getDrinkSound(ItemStack stack);
    @Invoker("getEatingSound") SoundEvent meldrite$getEatSound(ItemStack stack);
    @Invoker("setLivingEntityFlag") void meldrite$setLivingFlag(int mask, boolean enabled);
    @Invoker("detectEquipmentUpdates") void meldrite$sendEquipmentChanges();
}
