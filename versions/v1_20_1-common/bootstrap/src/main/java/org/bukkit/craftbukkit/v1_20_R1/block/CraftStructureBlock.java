package org.bukkit.craftbukkit.v1_20_R1.block;

import org.bukkit.util.BlockVector;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.StructureBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.block.structure.*;
import org.bukkit.craftbukkit.v1_20_R1.util.CraftBlockVector;

public class CraftStructureBlock extends CraftBlockEntityState<StructureBlockEntity> implements org.bukkit.block.Structure {
    public CraftStructureBlock(ServerLevel world, BlockPos pos, BlockState state, StructureBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public String getStructureName() { return snapshot.getStructureName(); }
    @Override public void setStructureName(String value) { snapshot.setStructureName(java.util.Objects.requireNonNull(value, "name")); }
    @Override public String getAuthor() { return snapshot.author; }
    @Override public void setAuthor(String value) { if (value == null || value.isEmpty()) throw new IllegalArgumentException("Author must not be empty"); snapshot.author = value; }
    @Override public void setAuthor(org.bukkit.entity.LivingEntity entity) { snapshot.createdBy(((org.bukkit.craftbukkit.v1_20_R1.entity.CraftLivingEntity) java.util.Objects.requireNonNull(entity)).getHandle()); }
    @Override public BlockVector getRelativePosition() { return CraftBlockVector.toBukkit(snapshot.getStructurePos()); }
    @Override public void setRelativePosition(BlockVector vector) { validate(vector, -48, 48); snapshot.setStructurePos(CraftBlockVector.toBlockPosition(vector)); }
    @Override public BlockVector getStructureSize() { return CraftBlockVector.toBukkit(snapshot.getStructureSize()); }
    @Override public void setStructureSize(BlockVector vector) { validate(vector, 0, 48); snapshot.setStructureSize(CraftBlockVector.toBlockPosition(vector)); }
    @Override public Mirror getMirror() { return Mirror.valueOf(snapshot.getMirror().name()); }
    @Override public void setMirror(Mirror value) { snapshot.setMirror(net.minecraft.world.level.block.Mirror.valueOf(java.util.Objects.requireNonNull(value).name())); }
    @Override public StructureRotation getRotation() { return StructureRotation.valueOf(snapshot.getRotation().name()); }
    @Override public void setRotation(StructureRotation value) { snapshot.setRotation(net.minecraft.world.level.block.Rotation.valueOf(java.util.Objects.requireNonNull(value).name())); }
    @Override public UsageMode getUsageMode() { return UsageMode.valueOf(snapshot.getMode().name()); }
    @Override public void setUsageMode(UsageMode value) {
        var mode = net.minecraft.world.level.block.state.properties.StructureMode.valueOf(java.util.Objects.requireNonNull(value).name());
        if (isSnapshot()) {
            var nbt = snapshot.saveWithoutMetadata();
            nbt.putString("mode", mode.name());
            snapshot.load(nbt);
        } else snapshot.setMode(mode);
        state = state.setValue(net.minecraft.world.level.block.StructureBlock.MODE, mode);
    }
    @Override public boolean isIgnoreEntities() { return snapshot.isIgnoreEntities(); }
    @Override public void setIgnoreEntities(boolean value) { snapshot.setIgnoreEntities(value); }
    @Override public boolean isShowAir() { return snapshot.getShowAir(); }
    @Override public void setShowAir(boolean value) { snapshot.setShowAir(value); }
    @Override public boolean isBoundingBoxVisible() { return snapshot.getShowBoundingBox(); }
    @Override public void setBoundingBoxVisible(boolean value) { snapshot.setShowBoundingBox(value); }
    @Override public float getIntegrity() { return snapshot.getIntegrity(); }
    @Override public void setIntegrity(float value) { if (!Float.isFinite(value) || value < 0 || value > 1) throw new IllegalArgumentException("Integrity must be between 0 and 1"); snapshot.setIntegrity(value); }
    @Override public long getSeed() { return snapshot.getSeed(); }
    @Override public void setSeed(long value) { snapshot.setSeed(value); }
    @Override public String getMetadata() { return snapshot.getMetaData(); }
    @Override public void setMetadata(String value) { java.util.Objects.requireNonNull(value, "metadata"); if (getUsageMode() == UsageMode.DATA) snapshot.setMetaData(value); }
    private static void validate(BlockVector vector, int min, int max) {
        java.util.Objects.requireNonNull(vector, "vector");
        if (vector.getBlockX() < min || vector.getBlockX() > max || vector.getBlockY() < min || vector.getBlockY() > max || vector.getBlockZ() < min || vector.getBlockZ() > max) throw new IllegalArgumentException("Structure vector must be between " + min + " and " + max);
    }
}
