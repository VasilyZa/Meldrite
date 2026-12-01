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
public interface LivingEntityPaperAccessMixin {
 @Accessor("lastHurt") float meldrite$getLastDamage(); @Accessor("lastHurt") void meldrite$setLastDamage(float value);
 @Accessor("noActionTime") int meldrite$getDespawnCounter(); @Accessor("noActionTime") void meldrite$setDespawnCounter(int value);
 @Accessor("lastHurtByPlayer") Player meldrite$getAttackingPlayer(); @Accessor("lastHurtByPlayer") void meldrite$setAttackingPlayer(Player value);
 @Accessor("jumping") boolean meldrite$isJumping();
 @Invoker("getHurtSound") SoundEvent meldrite$getHurtSound(DamageSource source); @Invoker("getDeathSound") SoundEvent meldrite$getDeathSound();
 @Invoker("getFallDamageSound") SoundEvent meldrite$getFallSound(int value); @Invoker("getDrinkingSound") SoundEvent meldrite$getDrinkSound(ItemStack value); @Invoker("getEatingSound") SoundEvent meldrite$getEatSound(ItemStack value);
 @Invoker("setLivingEntityFlag") void meldrite$setLivingFlag(int mask, boolean enabled); @Invoker("detectEquipmentUpdates") void meldrite$sendEquipmentChanges();
 @Invoker("getDamageAfterArmorAbsorb") float meldrite$armorDamage(DamageSource source, float amount);
 @Invoker("getDamageAfterMagicAbsorb") float meldrite$magicDamage(DamageSource source, float amount);
 @Invoker("actuallyHurt") void meldrite$applyDamage(DamageSource source, float amount);
 @Invoker("blockUsingShield") void meldrite$takeShieldHit(LivingEntity attacker);
}
