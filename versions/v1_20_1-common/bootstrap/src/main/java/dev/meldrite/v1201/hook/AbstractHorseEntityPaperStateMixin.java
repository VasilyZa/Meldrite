package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeHorseState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractHorse.class)
public abstract class AbstractHorseEntityPaperStateMixin implements NativeHorseState {
    @Unique private int meldrite$maxDomestication = -1;
    @Unique private boolean meldrite$forceRearing;
    @Override public int meldrite$maxDomestication() { return meldrite$maxDomestication; }
    @Override public void meldrite$maxDomestication(int value) { meldrite$maxDomestication = value; }
    @Override public void meldrite$forceRearing(boolean value) { meldrite$forceRearing = value; ((AbstractHorse) (Object) this).setStanding(value); }
    @Inject(method = "getMaxTemper", at = @At("HEAD"), cancellable = true)
    private void meldrite$temperLimit(CallbackInfoReturnable<Integer> callback) { if (meldrite$maxDomestication > 0) callback.setReturnValue(meldrite$maxDomestication); }
    @ModifyVariable(method = "setStanding", at = @At("HEAD"), argsOnly = true)
    private boolean meldrite$keepRearing(boolean angry) { return angry || meldrite$forceRearing; }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$writeTemper(CompoundTag nbt, CallbackInfo callback) { if (meldrite$maxDomestication > 0) nbt.putInt("Bukkit.MaxDomestication", meldrite$maxDomestication); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$readTemper(CompoundTag nbt, CallbackInfo callback) { meldrite$maxDomestication = nbt.contains("Bukkit.MaxDomestication", 3) && nbt.getInt("Bukkit.MaxDomestication") > 0 ? nbt.getInt("Bukkit.MaxDomestication") : -1; }
}
