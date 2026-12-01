package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.SmokerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CraftSmoker extends CraftFurnace implements org.bukkit.block.Smoker {
    public CraftSmoker(ServerLevel world, BlockPos position, BlockState state,
                       SmokerBlockEntity furnace, boolean useSnapshot) {
        super(world, position, state, furnace, useSnapshot);
    }
}
