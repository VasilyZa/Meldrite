package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.PathfinderMob;

public class CraftCreature extends CraftMob implements org.bukkit.entity.Creature {
    public CraftCreature(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public PathfinderMob getHandle() { return (PathfinderMob) super.getHandle(); }
}
