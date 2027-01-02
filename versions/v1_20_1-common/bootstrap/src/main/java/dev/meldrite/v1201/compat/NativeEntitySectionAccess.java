package dev.meldrite.v1201.compat;

import net.minecraft.world.level.entity.EntitySectionStorage;

/** Main-thread access to all native sections, including currently hidden entities. */
public interface NativeEntitySectionAccess {
    EntitySectionStorage<?> meldrite$generationEntitySections();
    int meldrite$visibleEntityCount();
}
