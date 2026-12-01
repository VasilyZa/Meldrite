package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.animal.Wolf;

public class CraftWolf extends CraftTameableAnimal implements org.bukkit.entity.Wolf {
    public CraftWolf(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Wolf getHandle() { return (Wolf) super.getHandle(); }
    @Override public boolean isAngry() { return getHandle().isAngry(); }
    @Override public void setAngry(boolean angry) { requireWritable(); if (angry) getHandle().startPersistentAngerTimer(); else getHandle().stopBeingAngry(); }
    @Override public org.bukkit.DyeColor getCollarColor() { return org.bukkit.DyeColor.getByWoolData((byte) getHandle().getCollarColor().getId()); }
    @Override public void setCollarColor(org.bukkit.DyeColor color) { requireWritable(); getHandle().setCollarColor(net.minecraft.world.item.DyeColor.byId(java.util.Objects.requireNonNull(color, "color").getWoolData())); }
    @Override public boolean isWet() { return getHandle().isWet(); }
    @Override public float getTailAngle() { return getHandle().getTailAngle(); }
    @Override public boolean isInterested() { return getHandle().isInterested(); }
    @Override public void setInterested(boolean flag) { requireWritable(); getHandle().setIsInterested(flag); }
}
