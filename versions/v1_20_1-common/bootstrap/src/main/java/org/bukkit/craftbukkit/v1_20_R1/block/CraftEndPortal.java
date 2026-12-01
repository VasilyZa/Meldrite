package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.TheEndPortalBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public class CraftEndPortal extends CraftBlockEntityState<TheEndPortalBlockEntity> {
    public CraftEndPortal(ServerLevel world, BlockPos pos, BlockState state, TheEndPortalBlockEntity tile, boolean snapshot) { super(world, pos, state, tile, snapshot); }
}
