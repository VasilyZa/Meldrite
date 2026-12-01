package org.bukkit.craftbukkit.v1_20_R1.tag;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import org.bukkit.Material;

public final class CraftBlockTag extends CraftTag<Block, Material> {
    public CraftBlockTag(Registry<Block> registry, TagKey<Block> tag) { super(registry, tag); }
    @Override protected Block toNative(Material material) {
        if (material.isLegacy() || !material.isBlock()) return null;
        return registry.getOptional(new ResourceLocation(material.getKey().getNamespace(), material.getKey().getKey())).orElse(null);
    }
    @Override protected Material toBukkit(Block block) {
        var id = registry.getKey(block);
        var material = dev.meldrite.v1201.compat.NativeMaterialProjection.material(block);
        if (material == null) throw new UnsupportedOperationException("UNREPRESENTABLE_NATIVE_BLOCK_TAG_MEMBER: " + id);
        return material;
    }
}
