package dev.meldrite.v1201.compat;

import net.minecraft.world.level.entity.EntityInLevelCallback;

/** Ownership survives region closure so detached objects cannot become live projections. */
public interface NativeLimitedRegionEntityAccess {
    NativeLimitedRegionEntities meldrite$generationEntityOwner();
    void meldrite$generationEntityOwner(NativeLimitedRegionEntities owner);
    EntityInLevelCallback meldrite$generationLevelCallback();
    void meldrite$restoreGenerationRemoval();
}
