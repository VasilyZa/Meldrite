package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

/** The config plugin binds Attribute.translationKey to its native registry entry. */
@Mixin(targets = "org.bukkit.attribute.Attribute", remap = false)
public abstract class NativeAttributeMixin { }
