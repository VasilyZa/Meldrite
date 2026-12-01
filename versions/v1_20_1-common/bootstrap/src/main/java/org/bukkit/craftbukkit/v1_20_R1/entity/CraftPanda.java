package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.animal.Panda;

public class CraftPanda extends CraftAnimals implements org.bukkit.entity.Panda {
    public CraftPanda(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Panda getHandle() { return (Panda) super.getHandle(); }
    private dev.meldrite.v1201.hook.PandaEntityPaperAccessMixin pandaState() { return (dev.meldrite.v1201.hook.PandaEntityPaperAccessMixin) getHandle(); }
    public static Gene fromNms(Panda.Gene gene) { return Gene.values()[java.util.Objects.requireNonNull(gene, "gene").ordinal()]; }
    public static Panda.Gene toNms(Gene gene) { return Panda.Gene.values()[java.util.Objects.requireNonNull(gene, "gene").ordinal()]; }
    @Override public Gene getMainGene() { return fromNms(getHandle().getMainGene()); }
    @Override public void setMainGene(Gene gene) { requireWritable(); getHandle().setMainGene(toNms(gene)); }
    @Override public Gene getHiddenGene() { return fromNms(getHandle().getHiddenGene()); }
    @Override public void setHiddenGene(Gene gene) { requireWritable(); getHandle().setHiddenGene(toNms(gene)); }
    @Override public boolean isRolling() { return getHandle().isRolling(); }
    @Override public void setRolling(boolean flag) { requireWritable(); getHandle().roll(flag); }
    @Override public boolean isSneezing() { return getHandle().isSneezing(); }
    @Override public void setSneezing(boolean flag) { requireWritable(); getHandle().sneeze(flag); }
    @Override public boolean isSitting() { return getHandle().isSitting(); }
    @Override public void setSitting(boolean flag) { requireWritable(); getHandle().sit(flag); }
    @Override public boolean isOnBack() { return getHandle().isOnBack(); }
    @Override public void setOnBack(boolean flag) { requireWritable(); getHandle().setOnBack(flag); }
    @Override public boolean isEating() { return getHandle().isEating(); }
    @Override public void setEating(boolean flag) { requireWritable(); getHandle().eat(flag); }
    @Override public boolean isScared() { return getHandle().isScared(); }
    @Override public int getUnhappyTicks() { return getHandle().getUnhappyCounter(); }
    @Override public void setUnhappyTicks(int ticks) { requireWritable(); getHandle().setUnhappyCounter(ticks); }
    @Override public int getSneezeTicks() { return getHandle().getSneezeCounter(); }
    @Override public void setSneezeTicks(int ticks) { requireWritable(); getHandle().setSneezeCounter(ticks); }
    @Override public int getEatingTicks() { return pandaState().meldrite$eatingTicks(); }
    @Override public void setEatingTicks(int ticks) { requireWritable(); pandaState().meldrite$eatingTicks(ticks); }
}
