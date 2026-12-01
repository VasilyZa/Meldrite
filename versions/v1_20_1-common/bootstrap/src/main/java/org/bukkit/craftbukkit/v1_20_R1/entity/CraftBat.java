package org.bukkit.craftbukkit.v1_20_R1.entity;
import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import dev.meldrite.v1201.hook.BatEntityPaperAccessMixin;
import net.minecraft.world.entity.ambient.Bat;
import org.bukkit.Location;
public class CraftBat extends CraftAmbient implements org.bukkit.entity.Bat {
    public CraftBat(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public Bat getHandle() { return (Bat) super.getHandle(); }
    @Override public boolean isAwake() { return !getHandle().isResting(); }
    @Override public void setAwake(boolean awake) { requireWritable(); getHandle().setResting(!awake); }
    @Override public Location getTargetLocation() { var pos = ((BatEntityPaperAccessMixin) getHandle()).meldrite$target(); return pos == null ? null : new Location(getWorld(), pos.getX(), pos.getY(), pos.getZ()); }
    @Override public void setTargetLocation(Location location) { requireWritable(); ((BatEntityPaperAccessMixin) getHandle()).meldrite$target(location == null ? null : new net.minecraft.core.BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ())); }
}
