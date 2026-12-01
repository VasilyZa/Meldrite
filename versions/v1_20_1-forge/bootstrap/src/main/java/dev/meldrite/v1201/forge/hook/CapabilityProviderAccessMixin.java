package dev.meldrite.v1201.forge.hook;

import net.minecraftforge.common.capabilities.CapabilityDispatcher;
import net.minecraftforge.common.capabilities.CapabilityProvider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Restores the original dispatcher and validity when an item update rejects migration. */
@Mixin(value = CapabilityProvider.class, remap = false)
public interface CapabilityProviderAccessMixin {
    @Accessor("capabilities")
    void meldrite$setCapabilities(CapabilityDispatcher dispatcher);

    @Accessor("capabilities")
    CapabilityDispatcher meldrite$getCapabilities();

    @Accessor("valid")
    boolean meldrite$capabilitiesValid();

    @Accessor("valid")
    void meldrite$setCapabilitiesValid(boolean valid);
}
