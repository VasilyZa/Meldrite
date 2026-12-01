package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.hook.HorseEntityPaperAccessMixin;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.animal.horse.Markings;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryHorse;

public class CraftHorse extends CraftAbstractHorse implements org.bukkit.entity.Horse {
    public CraftHorse(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Horse getHandle() { return (Horse) super.getHandle(); }
    @Override public Color getColor() { return Color.values()[getHandle().getVariant().getId()]; }
    @Override public void setColor(Color color) { java.util.Objects.requireNonNull(color, "color"); requireWritable(); ((HorseEntityPaperAccessMixin) getHandle()).meldrite$setVariant(net.minecraft.world.entity.animal.horse.Variant.byId(color.ordinal()), getHandle().getMarkings()); }
    @Override public Style getStyle() { return Style.values()[getHandle().getMarkings().getId()]; }
    @Override public void setStyle(Style style) { java.util.Objects.requireNonNull(style, "style"); requireWritable(); ((HorseEntityPaperAccessMixin) getHandle()).meldrite$setVariant(getHandle().getVariant(), Markings.byId(style.ordinal())); }
    @Override public boolean isCarryingChest() { return false; }
    @Override public void setCarryingChest(boolean value) { throw new UnsupportedOperationException("Horse cannot carry a chest"); }
    @Override public org.bukkit.inventory.HorseInventory getInventory() { return new CraftInventoryHorse(horseAccess().meldrite$getInventory(), this); }
}
