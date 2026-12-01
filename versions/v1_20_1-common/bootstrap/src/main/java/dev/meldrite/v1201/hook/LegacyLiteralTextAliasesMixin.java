package dev.meldrite.v1201.hook;

import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;

/** Installs the legacy String constructor without replacing native text identity. */
@Mixin(MutableComponent.class)
public abstract class LegacyLiteralTextAliasesMixin { }
