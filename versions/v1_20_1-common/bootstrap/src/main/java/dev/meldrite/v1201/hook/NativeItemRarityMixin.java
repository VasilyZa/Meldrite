package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

/** The config plugin resolves dynamic ItemRarity colors through their native style operators. */
@Mixin(targets = "io.papermc.paper.inventory.ItemRarity", remap = false)
public abstract class NativeItemRarityMixin { }
