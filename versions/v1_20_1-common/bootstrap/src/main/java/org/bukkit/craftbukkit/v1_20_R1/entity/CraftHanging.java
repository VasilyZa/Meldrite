package org.bukkit.craftbukkit.v1_20_R1.entity;
import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.paper.facade.FacadeContext;
import dev.meldrite.v1201.bridge.NativeEntityPort;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.decoration.HangingEntity;
import org.bukkit.block.BlockFace;
public class CraftHanging extends CraftEntity implements org.bukkit.entity.Hanging {
    public CraftHanging(EntityDelegate delegate, FacadeContext context, NativeEntityPort entities) { super(delegate, context, entities); }
    @Override public HangingEntity getHandle() { return (HangingEntity) super.getHandle(); }
    @Override public BlockFace getAttachedFace() { return getFacing().getOppositeFace(); }
    @Override public BlockFace getFacing() { var facing = getHandle().direction; return facing == null ? BlockFace.SELF : BlockFace.valueOf(facing.name()); }
    @Override public void setFacingDirection(BlockFace face) { setFacingDirection(face, false); }
    @Override public boolean setFacingDirection(BlockFace face, boolean force) {
        Direction direction = switch (java.util.Objects.requireNonNull(face, "face")) { case SOUTH -> Direction.SOUTH; case WEST -> Direction.WEST; case NORTH -> Direction.NORTH; case EAST -> Direction.EAST; default -> throw new IllegalArgumentException("Invalid hanging face: " + face); };
        return setDirection(direction, force);
    }
    protected boolean setDirection(Direction direction, boolean force) {
        delegate.requireWritable(); var entity = getHandle(); var old = entity.direction; entity.setDirection(direction);
        if (!force && !entity.survives()) { entity.setDirection(old); return false; }
        return true;
    }
    protected void update() {
        var entity = getHandle(); if (!(entity.level() instanceof net.minecraft.server.level.ServerLevel world)) return;
        var manager = world.getChunkSource(); manager.broadcast(entity, new net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket(entity.getId()));
        manager.broadcast(entity, entity.getAddEntityPacket()); var data = entity.getEntityData().getNonDefaultValues();
        if (data != null) manager.broadcast(entity, new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(entity.getId(), data));
    }
}
