package org.bukkit.craftbukkit.v1_20_R1;

import dev.meldrite.v1201.compat.NativeRegistryEnumProjection;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.decoration.PaintingVariant;
import org.bukkit.Art;

public final class CraftArt {
    private CraftArt() { }

    public static Art NotchToBukkit(Holder<PaintingVariant> entry) {
        return NativeRegistryEnumProjection.art(java.util.Objects.requireNonNull(entry, "entry").value());
    }

    public static Holder<PaintingVariant> BukkitToNotch(Art art) {
        var variant = NativeRegistryEnumProjection.art(art);
        var key = BuiltInRegistries.PAINTING_VARIANT.getResourceKey(variant)
                .orElseThrow(() -> new IllegalArgumentException("Unregistered native art: " + art.getKey()));
        return BuiltInRegistries.PAINTING_VARIANT.getHolderOrThrow(key);
    }
}
