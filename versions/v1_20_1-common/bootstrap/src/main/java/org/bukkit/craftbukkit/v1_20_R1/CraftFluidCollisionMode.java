package org.bukkit.craftbukkit.v1_20_R1;

public final class CraftFluidCollisionMode {
    private CraftFluidCollisionMode() { }
    public static net.minecraft.world.level.ClipContext.Fluid toNMS(org.bukkit.FluidCollisionMode mode) { return mode == null ? null : switch (mode) { case ALWAYS -> net.minecraft.world.level.ClipContext.Fluid.ANY; case SOURCE_ONLY -> net.minecraft.world.level.ClipContext.Fluid.SOURCE_ONLY; case NEVER -> net.minecraft.world.level.ClipContext.Fluid.NONE; }; }
}
