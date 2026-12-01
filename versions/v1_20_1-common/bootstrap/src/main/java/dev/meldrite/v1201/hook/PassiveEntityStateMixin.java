package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeAgeableState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.AgeableMob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AgeableMob.class)
public abstract class PassiveEntityStateMixin implements NativeAgeableState {
    @Unique private boolean meldrite$ageLocked;
    @Override public boolean meldrite$isAgeLocked() { return meldrite$ageLocked; }
    @Override public void meldrite$setAgeLocked(boolean lock) { meldrite$ageLocked = lock; }

    @Inject(method = "ageUp(IZ)V", at = @At("HEAD"), cancellable = true)
    private void meldrite$preventForcedGrowth(int age, boolean overGrow, CallbackInfo ci) {
        if (meldrite$ageLocked) ci.cancel();
    }

    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/AgeableMob;setAge(I)V"))
    private void meldrite$preventNaturalGrowth(AgeableMob entity, int age, Operation<Void> original) {
        if (!meldrite$ageLocked) original.call(entity, age);
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$writeAgeLock(CompoundTag nbt, CallbackInfo ci) {
        if (meldrite$ageLocked) nbt.putBoolean("AgeLocked", true);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$readAgeLock(CompoundTag nbt, CallbackInfo ci) {
        meldrite$ageLocked = nbt.getBoolean("AgeLocked");
    }
}
