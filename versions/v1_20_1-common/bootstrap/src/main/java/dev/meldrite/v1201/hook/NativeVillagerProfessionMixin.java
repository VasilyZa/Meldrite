package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

/** The config plugin preserves registered profession namespaces in API translation keys. */
@Mixin(targets = "org.bukkit.entity.Villager$Profession", remap = false)
public abstract class NativeVillagerProfessionMixin { }
