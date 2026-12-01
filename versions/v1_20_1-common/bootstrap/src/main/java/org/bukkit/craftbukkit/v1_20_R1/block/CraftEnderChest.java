package org.bukkit.craftbukkit.v1_20_R1.block;

import dev.meldrite.v1201.compat.NativeViewerState;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftEnderChest extends CraftBlockEntityState<EnderChestBlockEntity> implements org.bukkit.block.EnderChest {
    public CraftEnderChest(ServerLevel world, BlockPos pos, BlockState state, EnderChestBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
    private NativeViewerState lid() { return (NativeViewerState) liveTile().openersCounter; }
    @Override public void open() { requirePlaced(); lid().meldrite$setOpen(world, position, world.getBlockState(position), true); }
    @Override public void close() { requirePlaced(); lid().meldrite$setOpen(world, position, world.getBlockState(position), false); }
    @Override public boolean isOpen() { return lid().meldrite$isOpen(); }
}
