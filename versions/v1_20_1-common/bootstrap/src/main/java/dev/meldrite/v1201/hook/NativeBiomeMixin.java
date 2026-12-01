package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

/** The config plugin installs native, namespace-aware biome translation keys in the API. */
@Mixin(targets = "org.bukkit.block.Biome", remap = false)
public abstract class NativeBiomeMixin { }
