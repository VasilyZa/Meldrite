package org.bukkit.craftbukkit.v1_20_R1.inventory.trim;

import net.minecraft.world.item.armortrim.TrimMaterial;
import org.bukkit.NamespacedKey;

public final class CraftTrimMaterial implements org.bukkit.inventory.meta.trim.TrimMaterial {
    private final NamespacedKey key;
    private final TrimMaterial handle;
    public CraftTrimMaterial(NamespacedKey key, TrimMaterial handle) {
        this.key = java.util.Objects.requireNonNull(key); this.handle = java.util.Objects.requireNonNull(handle);
    }
    @Override public NamespacedKey getKey() { return key; }
    public TrimMaterial getHandle() { return handle; }
}
