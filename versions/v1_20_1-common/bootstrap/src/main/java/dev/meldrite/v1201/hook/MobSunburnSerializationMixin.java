package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeSunburnState;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobSunburnSerializationMixin {
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$writeSkeletonBurnRule(CompoundTag nbt, CallbackInfo callback) { if ((Object) this instanceof NativeSunburnState state && state.meldrite$hasSunburnOverride()) nbt.putBoolean("Paper.ShouldBurnInDay", state.meldrite$shouldBurnInDay()); }
}
