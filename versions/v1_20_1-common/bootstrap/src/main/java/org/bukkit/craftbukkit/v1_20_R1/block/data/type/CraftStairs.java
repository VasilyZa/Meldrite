package org.bukkit.craftbukkit.v1_20_R1.block.data.type;

import java.util.Map;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.StairsShape;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.craftbukkit.v1_20_R1.block.data.CraftDirectional;

/** Complete Stairs view using the four properties defined by StairsBlock. */
public abstract class CraftStairs extends CraftDirectional implements Stairs, Bisected {
    public CraftStairs(BlockState state) { super(state); }
    public CraftStairs(BlockState state, Map<Property<?>, Comparable<?>> parsedStates) { super(state, parsedStates); }
    @Override public Shape getShape() { return Shape.valueOf(this.<StairsShape>propertyValue("shape").name()); }
    @Override public void setShape(Shape shape) {
        java.util.Objects.requireNonNull(shape, "shape");
        propertyValue("shape", StairsShape.valueOf(shape.name()));
    }
    @Override public Half getHalf() { return Half.valueOf(this.<net.minecraft.world.level.block.state.properties.Half>propertyValue("half").name()); }
    @Override public void setHalf(Half half) {
        java.util.Objects.requireNonNull(half, "half");
        propertyValue("half", net.minecraft.world.level.block.state.properties.Half.valueOf(half.name()));
    }
    @Override public boolean isWaterlogged() { return propertyValue("waterlogged"); }
    @Override public void setWaterlogged(boolean waterlogged) { propertyValue("waterlogged", waterlogged); }
}
