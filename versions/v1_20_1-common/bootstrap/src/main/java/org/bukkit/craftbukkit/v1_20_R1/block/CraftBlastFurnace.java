package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CraftBlastFurnace extends CraftFurnace implements org.bukkit.block.BlastFurnace {
    public CraftBlastFurnace(ServerLevel world, BlockPos position, BlockState state,
                             BlastFurnaceBlockEntity furnace, boolean useSnapshot) {
        super(world, position, state, furnace, useSnapshot);
    }
}
