package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.ExplosiveProjectileNativeAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractHurtingProjectile.class)
public abstract class ExplosiveProjectilePaperStateMixin implements ExplosiveProjectileNativeAccess {
    @Unique private Float meldrite$yield;
    @Unique private Boolean meldrite$incendiary;

    @Override public float meldrite$getYield() {
        float nativeYield = (Object) this instanceof dev.meldrite.v1201.compat.FireballNativeAccess fireball
                ? fireball.meldrite$getExplosionPower() : 1.0F;
        return meldrite$resolveYield(nativeYield);
    }
    @Override public void meldrite$setYield(float value) { meldrite$yield = value; }
    @Override public boolean meldrite$isIncendiary() { return meldrite$resolveIncendiary(true); }
    @Override public void meldrite$setIncendiary(boolean value) { meldrite$incendiary = value; }
    @Override public float meldrite$resolveYield(float nativeYield) { return meldrite$yield == null ? nativeYield : meldrite$yield; }
    @Override public boolean meldrite$resolveIncendiary(boolean nativeValue) { return meldrite$incendiary == null ? nativeValue : meldrite$incendiary; }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$write(CompoundTag nbt, CallbackInfo ci) {
        if (meldrite$yield != null) nbt.putFloat("MeldriteYield", meldrite$yield);
        if (meldrite$incendiary != null) nbt.putBoolean("MeldriteIncendiary", meldrite$incendiary);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$read(CompoundTag nbt, CallbackInfo ci) {
        meldrite$yield = nbt.contains("MeldriteYield") ? nbt.getFloat("MeldriteYield") : null;
        meldrite$incendiary = nbt.contains("MeldriteIncendiary") ? nbt.getBoolean("MeldriteIncendiary") : null;
    }
}
