package org.bukkit.craftbukkit.v1_20_R1.block;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.EnchantmentTableBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class CraftEnchantingTable extends CraftNameableBlockEntityState<EnchantmentTableBlockEntity>
        implements org.bukkit.block.EnchantingTable {
    public CraftEnchantingTable(ServerLevel world, BlockPos position, BlockState state,
                                EnchantmentTableBlockEntity tile, boolean useSnapshot) {
        super(world, position, state, tile, useSnapshot);
    }

    @Override protected void setNativeCustomName(Component name) { snapshot.setCustomName(name); }
    @Override protected void setLiveCustomName(EnchantmentTableBlockEntity tile, Component name) { tile.setCustomName(name); }
}
