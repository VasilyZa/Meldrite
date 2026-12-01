package org.bukkit.craftbukkit.util;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;

/** Converts a dimension's registry key to its main Bukkit world key. */
public final class CraftDimensionUtil {
    private CraftDimensionUtil() {}

    public static ResourceKey<Level> getMainDimensionKey(Level world) {
        var dimension = world.dimensionTypeId();
        if (dimension == BuiltinDimensionTypes.OVERWORLD) return Level.OVERWORLD;
        if (dimension == BuiltinDimensionTypes.NETHER) return Level.NETHER;
        if (dimension == BuiltinDimensionTypes.END) return Level.END;
        return world.dimension();
    }
}
