package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.monster.Giant;

public final class CraftGiant extends CraftMonster implements org.bukkit.entity.Giant {
    public CraftGiant(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Giant getHandle() { return (Giant) super.getHandle(); }
}
