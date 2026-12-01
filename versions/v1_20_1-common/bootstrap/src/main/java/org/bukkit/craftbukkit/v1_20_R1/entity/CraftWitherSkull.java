package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.projectile.WitherSkull;

public class CraftWitherSkull extends CraftFireball implements org.bukkit.entity.WitherSkull {
    public CraftWitherSkull(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public WitherSkull getHandle() { return (WitherSkull) super.getHandle(); }
    @Override public boolean isCharged() { return getHandle().isDangerous(); }
    @Override public void setCharged(boolean charged) { delegate.requireWritable(); getHandle().setDangerous(charged); }
}
