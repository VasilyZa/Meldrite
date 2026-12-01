package org.bukkit.craftbukkit.v1_20_R1.block.impl;

import java.util.Map;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class CraftStairs extends org.bukkit.craftbukkit.v1_20_R1.block.data.type.CraftStairs {
    public CraftStairs(BlockState state) { this(state, null); }
    public CraftStairs(BlockState state, Map<Property<?>, Comparable<?>> parsedStates) { super(requireBlock(state, StairBlock.class), parsedStates); }
}
