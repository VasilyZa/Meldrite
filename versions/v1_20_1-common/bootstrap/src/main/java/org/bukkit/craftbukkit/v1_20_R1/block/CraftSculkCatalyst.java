package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.SculkCatalystBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftSculkCatalyst extends CraftBlockEntityState<SculkCatalystBlockEntity> implements org.bukkit.block.SculkCatalyst {
    public CraftSculkCatalyst(ServerLevel world, BlockPos pos, BlockState state, SculkCatalystBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    private void bloomAt(BlockPos target, int charge) {
        requirePlaced(); if (charge <= 0) throw new IllegalArgumentException("Charge must be positive");
        var tile = liveTile(); tile.getListener().bloom(world, position, tile.getBlockState(), world.random);
        tile.getListener().getSculkSpreader().addCursors(target, charge);
    }
    @Override public void bloom(org.bukkit.block.Block block, int charge) { java.util.Objects.requireNonNull(block, "block"); bloomAt(new BlockPos(block.getX(), block.getY(), block.getZ()), charge); }
    @Override public void bloom(io.papermc.paper.math.Position target, int charge) { java.util.Objects.requireNonNull(target, "position"); bloomAt(BlockPos.containing(target.x(), target.y(), target.z()), charge); }
}
