package org.bukkit.craftbukkit.v1_20_R1.tag;

import net.minecraft.core.Registry;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

public final class CraftEntityTag extends CraftTag<EntityType<?>, org.bukkit.entity.EntityType> {
    public CraftEntityTag(Registry<EntityType<?>> registry, TagKey<EntityType<?>> tag) { super(registry, tag); }
    @Override protected EntityType<?> toNative(org.bukkit.entity.EntityType type) {
        if (type == org.bukkit.entity.EntityType.UNKNOWN) return null;
        return dev.meldrite.v1201.compat.NativeEntityTypeProjection.nativeType(type);
    }
    @Override protected org.bukkit.entity.EntityType toBukkit(EntityType<?> type) {
        return dev.meldrite.v1201.compat.NativeEntityTypeProjection.bukkit(type);
    }
}
