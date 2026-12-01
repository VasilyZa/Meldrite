package org.bukkit.craftbukkit.v1_20_R1.tag;

import dev.meldrite.v1201.compat.NativeRegistryEnumProjection;
import net.minecraft.core.Registry;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.material.Fluid;

public final class CraftFluidTag extends CraftTag<Fluid, org.bukkit.Fluid> {
    public CraftFluidTag(Registry<Fluid> registry, TagKey<Fluid> tag) { super(registry, tag); }
    @Override protected Fluid toNative(org.bukkit.Fluid fluid) {
        return NativeRegistryEnumProjection.fluid(fluid);
    }
    @Override protected org.bukkit.Fluid toBukkit(Fluid fluid) {
        return NativeRegistryEnumProjection.fluid(fluid);
    }
}
