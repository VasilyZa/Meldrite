package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.animal.WaterAnimal;

public class CraftWaterMob extends CraftCreature implements org.bukkit.entity.WaterMob {
    public CraftWaterMob(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public WaterAnimal getHandle() { return (WaterAnimal) super.getHandle(); }
}
