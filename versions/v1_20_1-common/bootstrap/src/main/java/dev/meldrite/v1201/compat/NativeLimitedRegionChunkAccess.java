package dev.meldrite.v1201.compat;

import java.util.List;
import net.minecraft.nbt.CompoundTag;

/** Accessed only while holding NativeLimitedRegionStorage.LOCK. */
public interface NativeLimitedRegionChunkAccess {
    boolean meldrite$entitiesDelivered();
    void meldrite$entitiesDelivered(boolean delivered);
    void meldrite$replaceGenerationEntities(List<CompoundTag> entities);
}
