package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

/** Interface anchor for replacing the enum registry snapshots in the config plugin. */
@Mixin(targets = "org.bukkit.Registry", remap = false)
public interface NativeEntityTypeRegistryMixin { }
