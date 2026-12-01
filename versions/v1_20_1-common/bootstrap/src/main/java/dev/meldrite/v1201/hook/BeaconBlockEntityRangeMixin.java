package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeBeaconRange;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BeaconBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Adds Paper's persisted custom radius to the 1.20.1 beacon implementation. */
@Mixin(BeaconBlockEntity.class)
public abstract class BeaconBlockEntityRangeMixin implements NativeBeaconRange {
    @Unique private static final String MELDRITE_RANGE_TAG = "Paper.Range";
    @Unique private static final ThreadLocal<Double> MELDRITE_EFFECT_RANGE = new ThreadLocal<>();
    @Unique private double meldrite$effectRange = -1.0D;
    @Override public boolean meldrite$hasEffectRangeOverride() { return meldrite$effectRange >= 0.0D; }

    @Override public double meldrite$getEffectRange() {
        double value = meldrite$effectRange;
        return value >= 0.0D ? value : ((BeaconBlockEntityAccessMixin) (Object) this).meldrite$level() * 10.0D + 10.0D;
    }

    @Override public void meldrite$setEffectRange(double range) {
        if (!Double.isFinite(range) || range < 0.0D) throw new IllegalArgumentException("Beacon range must be finite and non-negative");
        meldrite$effectRange = range;
        ((BeaconBlockEntity) (Object) this).setChanged();
    }

    @Override public void meldrite$resetEffectRange() {
        meldrite$effectRange = -1.0D;
        ((BeaconBlockEntity) (Object) this).setChanged();
    }

    @Inject(method = "load", at = @At("TAIL"))
    private void meldrite$read(CompoundTag nbt, CallbackInfo callback) {
        var access = (BeaconBlockEntityAccessMixin) (Object) this;
        access.meldrite$level(nbt.getInt("Levels"));
        access.meldrite$primary(net.minecraft.world.effect.MobEffect.byId(nbt.getInt("Primary")));
        access.meldrite$secondary(net.minecraft.world.effect.MobEffect.byId(nbt.getInt("Secondary")));
        meldrite$effectRange = nbt.contains(MELDRITE_RANGE_TAG, 6) ? nbt.getDouble(MELDRITE_RANGE_TAG) : -1.0D;
    }

    @Inject(method = "saveAdditional", at = @At("TAIL"))
    private void meldrite$write(CompoundTag nbt, CallbackInfo callback) {
        if (meldrite$effectRange >= 0.0D) nbt.putDouble(MELDRITE_RANGE_TAG, meldrite$effectRange);
    }

    @WrapMethod(method = "applyEffects")
    private static void meldrite$withRange(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos, int level,
            net.minecraft.world.effect.MobEffect primary, net.minecraft.world.effect.MobEffect secondary, Operation<Void> original) {
        Double previous = MELDRITE_EFFECT_RANGE.get();
        if (world.getBlockEntity(pos) instanceof NativeBeaconRange beacon && beacon.meldrite$hasEffectRangeOverride()) {
            MELDRITE_EFFECT_RANGE.set(beacon.meldrite$getEffectRange());
        } else {
            MELDRITE_EFFECT_RANGE.remove();
        }
        try {
            original.call(world, pos, level, primary, secondary);
        } finally {
            if (previous == null) MELDRITE_EFFECT_RANGE.remove();
            else MELDRITE_EFFECT_RANGE.set(previous);
        }
    }

    @ModifyArg(method = "applyEffects", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/AABB;inflate(D)Lnet/minecraft/world/phys/AABB;"), index = 0)
    private static double meldrite$range(double vanillaRange) {
        Double range = MELDRITE_EFFECT_RANGE.get();
        return range == null ? vanillaRange : range;
    }
}
