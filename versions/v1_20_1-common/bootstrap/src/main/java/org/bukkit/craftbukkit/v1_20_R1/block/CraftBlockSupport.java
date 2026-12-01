package org.bukkit.craftbukkit.v1_20_R1.block;

public final class CraftBlockSupport {
    private CraftBlockSupport() { }
    public static org.bukkit.block.BlockSupport toBukkit(net.minecraft.world.level.block.SupportType type) { return org.bukkit.block.BlockSupport.valueOf(type.name()); }
    public static net.minecraft.world.level.block.SupportType toNMS(org.bukkit.block.BlockSupport type) { return net.minecraft.world.level.block.SupportType.valueOf(type.name()); }
}
