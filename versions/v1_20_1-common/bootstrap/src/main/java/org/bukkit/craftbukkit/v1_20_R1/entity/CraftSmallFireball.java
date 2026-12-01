package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.projectile.SmallFireball;

public final class CraftSmallFireball extends CraftSizedFireball implements org.bukkit.entity.SmallFireball {
    public CraftSmallFireball(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public SmallFireball getHandle() { return (SmallFireball) super.getHandle(); }
}
