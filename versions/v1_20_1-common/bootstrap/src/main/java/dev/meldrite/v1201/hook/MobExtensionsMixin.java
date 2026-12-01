package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.MobNativeAccess;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativeMobExtensions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftMob;
import org.bukkit.event.entity.EntityTargetEvent;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Mob.class)
public abstract class MobExtensionsMixin implements MobNativeAccess {
    @Shadow @Final protected GoalSelector goalSelector;
    public boolean aware = true;
    @Unique private EntityTargetEvent.TargetReason meldrite$targetReason = EntityTargetEvent.TargetReason.UNKNOWN;
    @Unique private boolean meldrite$fireTargetEvent = true;
    @Override public boolean meldrite$isAware() { return aware; }
    @Override public void meldrite$setAware(boolean value) { aware = value; }
    public CraftMob getBukkitMob() { return (CraftMob) NativeEntityExtensions.bukkit((Mob) (Object) this); }
    public net.minecraft.sounds.SoundEvent getAmbientSound0() { return ((MobEntityPaperAccessMixin) this).meldrite$ambientSound(); }
    public boolean setTarget(LivingEntity target, EntityTargetEvent.TargetReason reason, boolean fireEvent) { return meldrite$setTarget(target, reason, fireEvent); }
    @Override public boolean meldrite$setTarget(LivingEntity target, EntityTargetEvent.TargetReason reason, boolean fireEvent) {
        Mob mob = (Mob) (Object) this;
        NativeEntityExtensions.requireThread(mob);
        if (mob.getTarget() == target) return false;
        if (target != null && target.level() != mob.level()) throw new IllegalArgumentException("TARGET_IN_DIFFERENT_WORLD");
        LivingEntity previousTarget = mob.getTarget();
        var previousReason = meldrite$targetReason;
        boolean previousFireEvent = meldrite$fireTargetEvent;
        meldrite$targetReason = java.util.Objects.requireNonNull(reason, "reason");
        meldrite$fireTargetEvent = fireEvent;
        try {
            mob.setTarget(target);
        } finally {
            meldrite$targetReason = previousReason;
            meldrite$fireTargetEvent = previousFireEvent;
        }
        return mob.getTarget() != previousTarget;
    }
    @WrapOperation(method = "setTarget(Lnet/minecraft/world/entity/LivingEntity;)V", at = @At(value = "FIELD",
            target = "Lnet/minecraft/world/entity/Mob;target:Lnet/minecraft/world/entity/LivingEntity;",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD), require = 1)
    private void meldrite$targetEvent(Mob mob, LivingEntity target, Operation<Void> original) {
        if (!meldrite$fireTargetEvent || !NativeEntityExtensions.eventsAvailable() || mob.getTarget() == target) {
            original.call(mob, target);
            return;
        }
        var reason = meldrite$targetReason;
        boolean fireEvent = meldrite$fireTargetEvent;
        meldrite$targetReason = EntityTargetEvent.TargetReason.UNKNOWN;
        meldrite$fireTargetEvent = true;
        try {
            var event = NativeMobExtensions.targetEvent(mob, target, reason);
            if (event.isCancelled()) return;
            LivingEntity selected = event.getTarget() == null ? null : ((CraftLivingEntity) event.getTarget()).getHandle();
            if (selected != null && selected.level() != mob.level()) {
                throw new IllegalArgumentException("TARGET_IN_DIFFERENT_WORLD");
            }
            original.call(mob, selected);
        } finally {
            meldrite$targetReason = reason;
            meldrite$fireTargetEvent = fireEvent;
        }
    }
    @Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
    private void meldrite$awareness(CallbackInfo callback) {
        if (aware) return;
        Mob mob = (Mob) (Object) this;
        var living = (LivingEntityPaperAccessMixin) this;
        living.meldrite$setDespawnCounter(living.meldrite$getDespawnCounter() + 1);
        for (var goal : goalSelector.getAvailableGoals()) {
            if (goal.getGoal() instanceof FloatGoal swim) {
                if (swim.canUse()) swim.tick();
                mob.getJumpControl().tick();
                break;
            }
        }
        if (mob.isSensitiveToWater() && (mob.isInWaterOrRain() || mob.isInWaterOrBubble())) mob.hurt(mob.damageSources().drown(), 1.0f);
        callback.cancel();
    }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$writeAwareness(CompoundTag nbt, CallbackInfo callback) { if (!aware) nbt.putBoolean("Bukkit.Aware", false); }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$readAwareness(CompoundTag nbt, CallbackInfo callback) { aware = !nbt.contains("Bukkit.Aware") || nbt.getBoolean("Bukkit.Aware"); }
}
