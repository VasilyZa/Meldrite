package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.projectile.Snowball;

public final class CraftSnowball extends CraftThrowableProjectile implements org.bukkit.entity.Snowball {
    public CraftSnowball(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Snowball getHandle() { return (Snowball) super.getHandle(); }
}
