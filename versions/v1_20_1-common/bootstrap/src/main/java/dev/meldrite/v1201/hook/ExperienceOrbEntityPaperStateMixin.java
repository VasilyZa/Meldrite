package dev.meldrite.v1201.hook;

import net.minecraft.nbt.CompoundTag;
import org.bukkit.entity.ExperienceOrb;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(net.minecraft.world.entity.ExperienceOrb.class)
public abstract class ExperienceOrbEntityPaperStateMixin implements dev.meldrite.v1201.compat.ExperienceOrbNativeAccess {
    @Unique private java.util.UUID meldrite$triggerEntityId;
    @Unique private java.util.UUID meldrite$sourceEntityId;
    @Unique private ExperienceOrb.SpawnReason meldrite$spawnReason = ExperienceOrb.SpawnReason.UNKNOWN;
    @Accessor("age") public abstract int meldrite$getOrbAge();
    @Accessor("age") public abstract void meldrite$setOrbAge(int value);
    @Override @Accessor("value") public abstract int meldrite$getAmount();
    @Override @Accessor("value") public abstract void meldrite$setAmount(int value);
    @Override public java.util.UUID meldrite$getTriggerEntityId() { return meldrite$triggerEntityId; }
    @Override public void meldrite$setTriggerEntityId(java.util.UUID value) { meldrite$triggerEntityId = value; }
    @Override public java.util.UUID meldrite$getSourceEntityId() { return meldrite$sourceEntityId; }
    @Override public void meldrite$setSourceEntityId(java.util.UUID value) { meldrite$sourceEntityId = value; }
    @Override public ExperienceOrb.SpawnReason meldrite$getSpawnReason() { return meldrite$spawnReason; }
    @Override public void meldrite$setSpawnReason(ExperienceOrb.SpawnReason value) { meldrite$spawnReason = value == null ? ExperienceOrb.SpawnReason.UNKNOWN : value; }
    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$write(CompoundTag nbt, CallbackInfo ci) {
        if (meldrite$sourceEntityId == null && meldrite$triggerEntityId == null && meldrite$spawnReason == ExperienceOrb.SpawnReason.UNKNOWN) return;
        CompoundTag data = new CompoundTag();
        if (meldrite$sourceEntityId != null) data.putUUID("source", meldrite$sourceEntityId);
        if (meldrite$triggerEntityId != null) data.putUUID("trigger", meldrite$triggerEntityId);
        data.putString("reason", meldrite$spawnReason.name());
        nbt.put("Paper.ExpData", data);
    }
    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void meldrite$read(CompoundTag nbt, CallbackInfo ci) {
        if (!nbt.contains("Paper.ExpData")) return;
        CompoundTag data = nbt.getCompound("Paper.ExpData");
        meldrite$sourceEntityId = data.hasUUID("source") ? data.getUUID("source") : null;
        meldrite$triggerEntityId = data.hasUUID("trigger") ? data.getUUID("trigger") : null;
        if (data.contains("reason")) {
            try { meldrite$spawnReason = ExperienceOrb.SpawnReason.valueOf(data.getString("reason")); }
            catch (IllegalArgumentException ignored) { meldrite$spawnReason = ExperienceOrb.SpawnReason.UNKNOWN; }
        }
    }
}
