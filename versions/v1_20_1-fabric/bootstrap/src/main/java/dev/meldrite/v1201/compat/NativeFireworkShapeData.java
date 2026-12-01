package dev.meldrite.v1201.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.FireworkRocketItem.Shape;

/** Vanilla shape encoding, with explicit diagnostics for foreign named shapes. */
public final class NativeFireworkShapeData {
    private NativeFireworkShapeData() { }

    public static Shape read(CompoundTag tag) {
        Shape shape = NativeFireworkShapeProjection.numericShape(tag);
        if (tag.contains("forge:shape_type") && !shape.name().equals(tag.getString("forge:shape_type"))) {
            throw new UnsupportedOperationException("UNKNOWN_NATIVE_FIREWORK_SHAPE: " + tag.get("forge:shape_type"));
        }
        return shape;
    }

    public static void write(Shape shape, CompoundTag tag) {
        tag.putByte("Type", (byte) shape.getId());
    }
}
