package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeSunburnState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.monster.AbstractSkeleton;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AbstractSkeleton.class)
public abstract class AbstractSkeletonSunburnMixin implements NativeSunburnState {
    @Unique private boolean meldrite$burnInDay = true;
    @Unique private boolean meldrite$burnInDayOverridden;
    @Override public boolean meldrite$hasSunburnOverride() { return meldrite$burnInDayOverridden; }
    @Override public boolean meldrite$shouldBurnInDay() { return meldrite$burnInDay; }
    @Override public void meldrite$setShouldBurnInDay(boolean value) { meldrite$burnInDay = value; meldrite$burnInDayOverridden = true; }
    @WrapOperation(method = "aiStep", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/monster/AbstractSkeleton;isSunBurnTick()Z"))
    private boolean meldrite$daylightRule(AbstractSkeleton entity, Operation<Boolean> original) { return meldrite$burnInDay && original.call(entity); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$readBurnRule(CompoundTag nbt, CallbackInfo callback) { meldrite$burnInDayOverridden = nbt.contains("Paper.ShouldBurnInDay"); meldrite$burnInDay = !meldrite$burnInDayOverridden || nbt.getBoolean("Paper.ShouldBurnInDay"); }
}
