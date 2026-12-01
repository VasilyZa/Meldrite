package org.bukkit.craftbukkit.v1_20_R1.util;

public final class CraftBlockVector {
    private CraftBlockVector() { }
    public static net.minecraft.core.BlockPos toBlockPosition(org.bukkit.util.BlockVector vector) { return new net.minecraft.core.BlockPos(vector.getBlockX(), vector.getBlockY(), vector.getBlockZ()); }
    public static org.bukkit.util.BlockVector toBukkit(net.minecraft.core.Vec3i vector) { return new org.bukkit.util.BlockVector(vector.getX(), vector.getY(), vector.getZ()); }
}
