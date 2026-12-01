package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.world.entity.LivingEntity;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftLivingEntity;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(LivingEntity.class)
public abstract class PaperLivingEntityExtensionsMixin implements dev.meldrite.v1201.compat.PaperLivingPickupAccess {
    @org.spongepowered.asm.mixin.Unique private volatile Boolean meldrite$pickupOverride;
    @Override public Boolean meldrite$getPickupOverride() { return meldrite$pickupOverride; }
    @Override public void meldrite$setPickupOverride(Boolean pickup) { meldrite$pickupOverride = pickup; }

    @org.spongepowered.asm.mixin.injection.Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$writePickup(net.minecraft.nbt.CompoundTag nbt, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (meldrite$pickupOverride != null) nbt.putBoolean("Bukkit.CanPickUpLoot", meldrite$pickupOverride);
    }
    @org.spongepowered.asm.mixin.injection.Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$readPickup(net.minecraft.nbt.CompoundTag nbt, org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        meldrite$pickupOverride = nbt.contains("Bukkit.CanPickUpLoot", net.minecraft.nbt.Tag.TAG_ANY_NUMERIC)
                ? nbt.getBoolean("Bukkit.CanPickUpLoot") : null;
    }
    public CraftLivingEntity getBukkitLivingEntity() {
        return (CraftLivingEntity) NativeEntityExtensions.bukkit((LivingEntity) (Object) this);
    }

    @com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation(method = "aiStep",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/LivingEntity;setTicksFrozen(I)V"), require = 2)
    private void meldrite$freezeProgression(LivingEntity entity, int ticks,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        if (!NativeEntityExtensions.state(entity).meldrite$isFreezeTickingLocked()) original.call(entity, ticks);
    }

    @ModifyConstant(method = "hurt", constant = @Constant(intValue = 20), require = 1)
    private int meldrite$damageRegen(int vanillaTicks) {
        return NativeEntityExtensions.state((LivingEntity) (Object) this).meldrite$getMaximumNoDamageTicks();
    }

    @ModifyConstant(method = "isBlocking", constant = @Constant(intValue = 5), require = 1)
    private int meldrite$shieldDelay(int vanilla) { return getShieldBlockingDelay(); }

    public int getShieldBlockingDelay() { return NativeEntityExtensions.state((LivingEntity) (Object) this).meldrite$getShieldBlockingDelay(); }
    public void setShieldBlockingDelay(int delay) { NativeEntityExtensions.state((LivingEntity) (Object) this).meldrite$setShieldBlockingDelay(delay); }
}
