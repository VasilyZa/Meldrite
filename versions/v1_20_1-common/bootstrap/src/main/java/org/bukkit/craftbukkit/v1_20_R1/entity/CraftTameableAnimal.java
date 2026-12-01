package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.TamableAnimal;

public class CraftTameableAnimal extends CraftAnimals implements org.bukkit.entity.Tameable, org.bukkit.entity.Sittable {
    public CraftTameableAnimal(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public TamableAnimal getHandle() { return (TamableAnimal) super.getHandle(); }
    @Override public boolean isTamed() { return getHandle().isTame(); }
    @Override public void setTamed(boolean tame) { requireWritable(); getHandle().setTame(tame); if (!tame) getHandle().setOwnerUUID(null); }
    @Override public java.util.UUID getOwnerUniqueId() { return getHandle().getOwnerUUID(); }
    public java.util.UUID getOwnerUUID() { return getOwnerUniqueId(); }
    public void setOwnerUUID(java.util.UUID uuid) { requireWritable(); getHandle().setOwnerUUID(uuid); }
    @Override public org.bukkit.entity.AnimalTamer getOwner() {
        var uuid = getOwnerUniqueId();
        if (uuid == null) return null;
        var player = getServer().getPlayer(uuid);
        return player != null ? player : getServer().getOfflinePlayer(uuid);
    }
    @Override public void setOwner(org.bukkit.entity.AnimalTamer owner) {
        requireWritable();
        if (owner == null) { setTamed(false); return; }
        getHandle().setTame(true); getHandle().setOwnerUUID(owner.getUniqueId());
        ((dev.meldrite.v1201.compat.MobNativeAccess) getHandle()).meldrite$setTarget(null, null, false);
    }
    @Override public boolean isSitting() { return getHandle().isInSittingPose(); }
    @Override public void setSitting(boolean sitting) { requireWritable(); getHandle().setInSittingPose(sitting); getHandle().setOrderedToSit(sitting); }
}
