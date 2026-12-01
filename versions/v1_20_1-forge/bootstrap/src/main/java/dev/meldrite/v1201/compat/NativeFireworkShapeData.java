package dev.meldrite.v1201.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.FireworkRocketItem.Shape;

/** Forge's named shape tag remains authoritative when numeric ids overlap. */
public final class NativeFireworkShapeData {
    private NativeFireworkShapeData() { }

    public static Shape read(CompoundTag tag) {
        if (!tag.contains("forge:shape_type")) return NativeFireworkShapeProjection.numericShape(tag);
        if (!tag.contains("forge:shape_type", Tag.TAG_STRING)) {
            throw new IllegalArgumentException("INVALID_NATIVE_FIREWORK_SHAPE_NAME");
        }
        String name = tag.getString("forge:shape_type");
        for (Shape shape : Shape.values()) {
            if (shape.name().equals(name)) return shape;
        }
        throw new UnsupportedOperationException("UNKNOWN_NATIVE_FIREWORK_SHAPE: " + name);
    }

    public static void write(Shape shape, CompoundTag tag) {
        shape.save(tag);
    }
}
