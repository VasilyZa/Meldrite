package org.bukkit.craftbukkit.v1_20_R1.structure;

import java.util.List;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import org.bukkit.block.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;

public class CraftPalette implements org.bukkit.structure.Palette {
    private final StructureTemplate.Palette palette;
    public CraftPalette(StructureTemplate.Palette palette) { this.palette = java.util.Objects.requireNonNull(palette); }
    @Override public int getBlockCount() { return palette.blocks().size(); }
    @Override public List<BlockState> getBlocks() {
        return palette.blocks().stream().map(info -> {
            BlockEntity tile = null;
            if (info.state().getBlock() instanceof EntityBlock provider) {
                tile = provider.newBlockEntity(info.pos(), info.state());
                if (tile != null && info.nbt() != null) {
                    tile.load(info.nbt().copy());
                    ((dev.meldrite.v1201.compat.NativeBlockEntityPersistentDataAccess) tile).meldrite$loadPersistentData(info.nbt().getCompound("BukkitValues").copy());
                }
            }
            return CraftBlockState.createUnplaced(info.state(), tile);
        }).toList();
    }
}
