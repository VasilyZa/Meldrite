package dev.meldrite.v1201.hook;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractArrow.class)
public interface PersistentProjectileEntityAccess {
    @Accessor("inGround") boolean meldrite$isInGround();
    @Accessor("inGround") void meldrite$setInGround(boolean value);
    @Accessor("lastState") BlockState meldrite$getInBlockState();
    @Accessor("pickup") AbstractArrow.Pickup meldrite$getPickupType();
    @Accessor("pickup") void meldrite$setPickupType(AbstractArrow.Pickup value);
    @Accessor("life") int meldrite$getLife();
    @Accessor("life") void meldrite$setLife(int value);
    @Accessor("soundEvent") SoundEvent meldrite$getSound();
    @Accessor("soundEvent") void meldrite$setSound(SoundEvent value);
    @Invoker("getPickupItem") ItemStack meldrite$asItemStack();
    @Invoker("getDefaultHitGroundSoundEvent") SoundEvent meldrite$getHitSound();
}
