package org.bukkit.craftbukkit.v1_20_R1.entity;

import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.Dolphin;
import org.bukkit.Location;

public class CraftDolphin extends CraftWaterMob implements org.bukkit.entity.Dolphin {
    public CraftDolphin(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Dolphin getHandle() { return (Dolphin) super.getHandle(); }
    @Override public int getMoistness() { return getHandle().getMoistnessLevel(); }
    @Override public void setMoistness(int moistness) { requireWritable(); getHandle().setMoisntessLevel(moistness); }
    @Override public boolean hasFish() { return getHandle().gotFish(); }
    @Override public void setHasFish(boolean value) { requireWritable(); getHandle().setGotFish(value); }
    @Override public Location getTreasureLocation() { var pos = getHandle().getTreasurePos(); return new Location(getWorld(), pos.getX(), pos.getY(), pos.getZ()); }
    @Override public void setTreasureLocation(Location location) { java.util.Objects.requireNonNull(location, "location").checkFinite(); requireWritable(); getHandle().setTreasurePos(BlockPos.containing(location.getX(), location.getY(), location.getZ())); }
}
