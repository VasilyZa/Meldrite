package org.bukkit.craftbukkit.v1_20_R1.block.impl;

import java.util.Map;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftOrientable;

public final class CraftRotatable extends CraftOrientable {
    public CraftRotatable(BlockState state) { this(state, null); }
    public CraftRotatable(BlockState state, Map<Property<?>, Comparable<?>> parsedStates) { super(requireBlock(state, RotatedPillarBlock.class), parsedStates); }
}
