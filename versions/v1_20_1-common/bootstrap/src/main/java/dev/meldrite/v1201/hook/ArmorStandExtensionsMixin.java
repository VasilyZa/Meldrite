package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.ArmorStandNativeAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ArmorStand.class)
public abstract class ArmorStandExtensionsMixin extends LivingEntity implements ArmorStandNativeAccess {
    @Unique private boolean meldrite$canMove = true;
    @Unique private boolean meldrite$canTick = true;
    @Unique private boolean meldrite$canTickSetByApi;
    protected ArmorStandExtensionsMixin(EntityType<? extends LivingEntity> type, Level world) { super(type, world); }
    @Invoker("setSmall") public abstract void meldrite$setSmall(boolean small);
    @Invoker("setMarker") public abstract void meldrite$setMarker(boolean marker);
    @Accessor("disabledSlots") public abstract int meldrite$getDisabledSlots();
    @Accessor("disabledSlots") public abstract void meldrite$setDisabledSlots(int slots);
    @Invoker("isDisabled") public abstract boolean meldrite$isSlotDisabled(net.minecraft.world.entity.EquipmentSlot slot);
    @Override public boolean meldrite$canMove() { return meldrite$canMove; }
    @Override public void meldrite$setCanMove(boolean move) { meldrite$canMove = move; }
    @Override public boolean meldrite$canTick() { return meldrite$canTick; }
    @Override public void meldrite$setCanTick(boolean tick) { meldrite$canTick = tick; meldrite$canTickSetByApi = true; }
    @Override public void move(MoverType type, Vec3 movement) { if (meldrite$canMove) super.move(type, movement); }
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void meldrite$skipDisabledTick(CallbackInfo callback) {
        if (!meldrite$canTick) {
            // Keep tracked poses and equipment coherent without advancing simulation.
            var stand = (ArmorStand) (Object) this;
            var tracker = stand.getEntityData();
            stand.setHeadPose(tracker.get(ArmorStand.DATA_HEAD_POSE));
            stand.setBodyPose(tracker.get(ArmorStand.DATA_BODY_POSE));
            stand.setLeftArmPose(tracker.get(ArmorStand.DATA_LEFT_ARM_POSE));
            stand.setRightArmPose(tracker.get(ArmorStand.DATA_RIGHT_ARM_POSE));
            stand.setLeftLegPose(tracker.get(ArmorStand.DATA_LEFT_LEG_POSE));
            stand.setRightLegPose(tracker.get(ArmorStand.DATA_RIGHT_LEG_POSE));
            ((LivingEntityPaperAccessMixin) this).meldrite$sendEquipmentChanges();
            callback.cancel();
        }
    }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$writeTickOverride(CompoundTag nbt, CallbackInfo callback) {
        if (meldrite$canTickSetByApi) nbt.putBoolean("Paper.CanTickOverride", meldrite$canTick);
    }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$readTickOverride(CompoundTag nbt, CallbackInfo callback) {
        if (nbt.contains("Paper.CanTickOverride")) {
            meldrite$canTick = nbt.getBoolean("Paper.CanTickOverride");
            meldrite$canTickSetByApi = true;
        }
    }
}
