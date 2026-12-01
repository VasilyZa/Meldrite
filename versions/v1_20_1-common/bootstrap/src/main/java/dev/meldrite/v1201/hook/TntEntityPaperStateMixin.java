package dev.meldrite.v1201.hook;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.PrimedTnt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(PrimedTnt.class)
public abstract class TntEntityPaperStateMixin implements dev.meldrite.v1201.compat.TntNativeAccess {
    @Unique private Float meldrite$yield;
    @Unique private Boolean meldrite$incendiary;
    @Override @Accessor("owner") public abstract net.minecraft.world.entity.LivingEntity meldrite$getSource();
    @Override @Accessor("owner") public abstract void meldrite$setSource(net.minecraft.world.entity.LivingEntity value);
    @Override public float meldrite$getYield() { return meldrite$resolveYield(4.0F); }
    @Override public void meldrite$setYield(float value) { meldrite$yield = value; }
    @Override public boolean meldrite$isIncendiary() { return meldrite$resolveIncendiary(false); }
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
