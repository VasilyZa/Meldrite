package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.compat.NativeRegistryEnumProjection;
import net.minecraft.world.entity.animal.frog.Frog;

public class CraftFrog extends CraftAnimals implements org.bukkit.entity.Frog {
    public CraftFrog(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Frog getHandle() { return (Frog) super.getHandle(); }
    @Override public org.bukkit.entity.Entity getTongueTarget() { return getHandle().getTongueTarget().map(dev.meldrite.v1201.compat.NativeEntityExtensions::bukkit).orElse(null); }
    @Override public void setTongueTarget(org.bukkit.entity.Entity target) {
        requireWritable(); if (target == null) getHandle().eraseTongueTarget();
        else { if (!(target instanceof CraftEntity craft) || craft.getWorld() != getWorld()) throw new IllegalArgumentException("Tongue target must be a native entity in the same world"); getHandle().setTongueTarget(craft.getHandle()); }
    }
    @Override public Variant getVariant() {
        return NativeRegistryEnumProjection.frogVariant(getHandle().getVariant());
    }
    @Override public void setVariant(Variant variant) {
        requireWritable();
        getHandle().setVariant(NativeRegistryEnumProjection.frogVariant(variant));
    }
}
