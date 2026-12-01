package org.bukkit.craftbukkit.v1_20_R1.entity;
import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.ambient.AmbientCreature;
public class CraftAmbient extends CraftMob implements org.bukkit.entity.Ambient {
    public CraftAmbient(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public AmbientCreature getHandle() { return (AmbientCreature) super.getHandle(); }
}
