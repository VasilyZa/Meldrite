package dev.meldrite.v1201.hook;

import net.minecraft.nbt.NbtAccounter;
import org.spongepowered.asm.mixin.Mixin;

/** Marker for the modern unlimited NBT tracker factory. */
@Mixin(NbtAccounter.class)
public abstract class LegacyNbtTagSizeTrackerAliasesMixin {
}
