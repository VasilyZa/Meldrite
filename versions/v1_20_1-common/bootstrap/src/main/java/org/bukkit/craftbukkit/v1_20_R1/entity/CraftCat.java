package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.compat.NativeRegistryEnumProjection;
import net.minecraft.world.entity.animal.Cat;

public class CraftCat extends CraftTameableAnimal implements org.bukkit.entity.Cat {
    public CraftCat(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Cat getHandle() { return (Cat) super.getHandle(); }
    @Override public Type getCatType() {
        return NativeRegistryEnumProjection.catVariant(getHandle().getVariant());
    }
    @Override public void setCatType(Type type) {
        requireWritable();
        getHandle().setVariant(NativeRegistryEnumProjection.catVariant(type));
    }
    @Override public org.bukkit.DyeColor getCollarColor() { return org.bukkit.DyeColor.getByWoolData((byte) getHandle().getCollarColor().getId()); }
    @Override public void setCollarColor(org.bukkit.DyeColor color) { requireWritable(); getHandle().setCollarColor(net.minecraft.world.item.DyeColor.byId(java.util.Objects.requireNonNull(color, "color").getWoolData())); }
    @Override public void setLyingDown(boolean value) { requireWritable(); getHandle().setLying(value); }
    @Override public boolean isLyingDown() { return getHandle().isLying(); }
    @Override public void setHeadUp(boolean value) { requireWritable(); getHandle().setRelaxStateOne(value); }
    @Override public boolean isHeadUp() { return getHandle().isRelaxStateOne(); }
}
