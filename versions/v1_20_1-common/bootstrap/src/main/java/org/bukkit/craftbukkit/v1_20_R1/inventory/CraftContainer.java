package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Historical inventory package alias retained by CraftBukkit plugins. */
public class CraftContainer extends org.bukkit.craftbukkit.v1_20_R1.block.CraftContainer {
    public CraftContainer(ServerLevel world, BlockPos position, BlockState state, BaseContainerBlockEntity container, boolean useSnapshot) {
        super(world, position, state, container, useSnapshot);
    }
}
