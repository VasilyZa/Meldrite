package org.bukkit.craftbukkit.v1_20_R1.tag;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import org.bukkit.Material;

public final class CraftItemTag extends CraftTag<Item, Material> {
    public CraftItemTag(Registry<Item> registry, TagKey<Item> tag) { super(registry, tag); }
    @Override protected Item toNative(Material material) {
        if (material.isLegacy() || !material.isItem()) return null;
        return registry.getOptional(new ResourceLocation(material.getKey().getNamespace(), material.getKey().getKey())).orElse(null);
    }
    @Override protected Material toBukkit(Item item) {
        var id = registry.getKey(item);
        var material = dev.meldrite.v1201.compat.NativeMaterialProjection.material(item);
        if (material == null) throw new UnsupportedOperationException("UNREPRESENTABLE_NATIVE_ITEM_TAG_MEMBER: " + id);
        return material;
    }
}
