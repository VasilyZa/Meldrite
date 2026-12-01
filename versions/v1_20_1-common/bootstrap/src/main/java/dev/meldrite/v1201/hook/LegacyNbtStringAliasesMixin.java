package dev.meldrite.v1201.hook;

import net.minecraft.nbt.StringTag;
import org.spongepowered.asm.mixin.Mixin;

/** Official 1.20.1 NBT string factory under legacy method names. */
@Mixin(StringTag.class)
public abstract class LegacyNbtStringAliasesMixin {
}
