package org.bukkit.craftbukkit.v1_20_R1.block.impl;

import java.util.Map;
import net.minecraft.world.level.block.TrappedChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class CraftChestTrapped extends CraftChest {
    public CraftChestTrapped(BlockState state) { this(state, null); }
    public CraftChestTrapped(BlockState state, Map<Property<?>, Comparable<?>> parsedStates) { super(requireBlock(state, TrappedChestBlock.class), parsedStates); }
}
