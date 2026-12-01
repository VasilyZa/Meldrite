package org.bukkit.craftbukkit.v1_20_R1;

public final class CraftHeightMap {
    private CraftHeightMap() { }
    public static net.minecraft.world.level.levelgen.Heightmap.Types toNMS(org.bukkit.HeightMap type) { return net.minecraft.world.level.levelgen.Heightmap.Types.valueOf(type.name()); }
    public static org.bukkit.HeightMap fromNMS(net.minecraft.world.level.levelgen.Heightmap.Types type) { return org.bukkit.HeightMap.valueOf(type.name()); }
}
