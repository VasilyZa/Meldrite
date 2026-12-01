package org.bukkit.craftbukkit.v1_20_R1.block.impl;

import java.util.Map;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class CraftStepAbstract extends org.bukkit.craftbukkit.v1_20_R1.block.data.type.CraftSlab {
    public CraftStepAbstract(BlockState state) { this(state, null); }
    public CraftStepAbstract(BlockState state, Map<Property<?>, Comparable<?>> parsedStates) { super(requireBlock(state, SlabBlock.class), parsedStates); }
}
