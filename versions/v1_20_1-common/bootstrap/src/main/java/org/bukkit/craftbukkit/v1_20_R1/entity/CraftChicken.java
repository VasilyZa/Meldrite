package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.animal.Chicken;

public class CraftChicken extends CraftAnimals implements org.bukkit.entity.Chicken {
    public CraftChicken(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Chicken getHandle() { return (Chicken) super.getHandle(); }
    @Override public boolean isChickenJockey() { return getHandle().isChickenJockey(); }
    @Override public void setIsChickenJockey(boolean jockey) { requireWritable(); getHandle().setChickenJockey(jockey); }
    @Override public int getEggLayTime() { return getHandle().eggTime; }
    @Override public void setEggLayTime(int ticks) { requireWritable(); getHandle().eggTime = ticks; }
}
