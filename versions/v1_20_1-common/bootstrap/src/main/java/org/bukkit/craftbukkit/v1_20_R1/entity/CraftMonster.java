package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.monster.Monster;

/** Shared Bukkit Monster projection for native hostile mobs. */
public class CraftMonster extends CraftCreature implements org.bukkit.entity.Monster, CraftEnemy {
    public CraftMonster(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Monster getHandle() { return (Monster) super.getHandle(); }
}
