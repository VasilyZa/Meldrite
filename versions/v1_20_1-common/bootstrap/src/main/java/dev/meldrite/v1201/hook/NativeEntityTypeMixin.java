package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

/** The config plugin installs the EntityType API transform before the enum is defined. */
@Mixin(targets = "org.bukkit.entity.EntityType", remap = false)
public abstract class NativeEntityTypeMixin { }
