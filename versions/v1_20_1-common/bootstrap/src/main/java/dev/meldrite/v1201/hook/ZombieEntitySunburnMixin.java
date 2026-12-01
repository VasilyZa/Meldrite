package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeSunburnState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.monster.Zombie;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Zombie.class)
public abstract class ZombieEntitySunburnMixin implements NativeSunburnState {
    @Unique private boolean meldrite$burnInDay = true;
    @Unique private boolean meldrite$burnInDayOverridden;
    @Override public boolean meldrite$hasSunburnOverride() { return meldrite$burnInDayOverridden; }
    @Override public boolean meldrite$shouldBurnInDay() { return ((ZombieEntityPaperAccessMixin) this).meldrite$burnsInDaylight(); }
    @Override public void meldrite$setShouldBurnInDay(boolean value) { meldrite$burnInDay = value; meldrite$burnInDayOverridden = true; }
    @Inject(method = "isSunSensitive", at = @At("HEAD"), cancellable = true)
    private void meldrite$daylightRule(CallbackInfoReturnable<Boolean> callback) { if (meldrite$burnInDayOverridden) callback.setReturnValue(meldrite$burnInDay); }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$writeBurnRule(CompoundTag nbt, CallbackInfo callback) { if (meldrite$burnInDayOverridden) nbt.putBoolean("Paper.ShouldBurnInDay", meldrite$burnInDay); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$readBurnRule(CompoundTag nbt, CallbackInfo callback) { meldrite$burnInDayOverridden = nbt.contains("Paper.ShouldBurnInDay"); meldrite$burnInDay = !meldrite$burnInDayOverridden || nbt.getBoolean("Paper.ShouldBurnInDay"); }
}
