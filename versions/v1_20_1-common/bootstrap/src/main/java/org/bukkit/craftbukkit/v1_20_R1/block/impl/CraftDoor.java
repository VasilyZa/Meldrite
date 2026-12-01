package org.bukkit.craftbukkit.v1_20_R1.block.impl;

import java.util.Map;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

public final class CraftDoor extends org.bukkit.craftbukkit.v1_20_R1.block.data.type.CraftDoor {
    public CraftDoor(BlockState state) { this(state, null); }
    public CraftDoor(BlockState state, Map<Property<?>, Comparable<?>> parsedStates) { super(requireBlock(state, DoorBlock.class), parsedStates); }
}
