package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

/** The config plugin exposes the native title translation key for projected creative tabs. */
@Mixin(targets = "org.bukkit.inventory.CreativeCategory", remap = false)
public abstract class NativeCreativeCategoryMixin { }
