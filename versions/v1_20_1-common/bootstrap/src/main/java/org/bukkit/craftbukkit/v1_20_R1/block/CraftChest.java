package org.bukkit.craftbukkit.v1_20_R1.block;

import dev.meldrite.v1201.compat.NativeViewerState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventory;

public class CraftChest extends CraftLootable<ChestBlockEntity> implements org.bukkit.block.Chest {
    public CraftChest(ServerLevel world, BlockPos pos, BlockState state, ChestBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    @Override public org.bukkit.inventory.Inventory getBlockInventory() { return new CraftInventory(liveTile(), this); }
    private NativeViewerState lid() { return (NativeViewerState) liveTile().openersCounter; }
    @Override public void open() { requirePlaced(); lid().meldrite$setOpen(world, position, world.getBlockState(position), true); }
    @Override public void close() { requirePlaced(); lid().meldrite$setOpen(world, position, world.getBlockState(position), false); }
    @Override public boolean isOpen() { return lid().meldrite$isOpen(); }
}
