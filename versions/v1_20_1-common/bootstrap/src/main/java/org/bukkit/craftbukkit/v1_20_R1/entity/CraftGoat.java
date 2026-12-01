package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.world.entity.animal.goat.Goat;

public class CraftGoat extends CraftAnimals implements org.bukkit.entity.Goat {
    public CraftGoat(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Goat getHandle() { return (Goat) super.getHandle(); }
    @Override public boolean hasLeftHorn() { return getHandle().hasLeftHorn(); }
    @Override public void setLeftHorn(boolean value) { requireWritable(); getHandle().getEntityData().set(dev.meldrite.v1201.hook.GoatEntityPaperAccessMixin.meldrite$leftHorn(), value); }
    @Override public boolean hasRightHorn() { return getHandle().hasRightHorn(); }
    @Override public void setRightHorn(boolean value) { requireWritable(); getHandle().getEntityData().set(dev.meldrite.v1201.hook.GoatEntityPaperAccessMixin.meldrite$rightHorn(), value); }
    @Override public boolean isScreaming() { return getHandle().isScreamingGoat(); }
    @Override public void setScreaming(boolean value) { requireWritable(); getHandle().setScreamingGoat(value); }
    @Override public void ram(org.bukkit.entity.LivingEntity target) {
        requireWritable();
        if (!(target instanceof CraftLivingEntity craft) || craft.getWorld() != getWorld()) throw new IllegalArgumentException("Ram target must be a native living entity in same world");
        var brain = getHandle().getBrain();
        brain.setMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.RAM_TARGET, craft.getHandle().position());
        brain.eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.RAM_COOLDOWN_TICKS);
        brain.eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.BREED_TARGET);
        brain.eraseMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.TEMPTING_PLAYER);
        brain.setActiveActivityIfPossible(net.minecraft.world.entity.schedule.Activity.RAM);
    }
}
