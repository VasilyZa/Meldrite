package dev.meldrite.v1201.compat;

import java.util.List;
import net.minecraft.network.syncher.SynchedEntityData;

/** A complete metadata snapshot, including values currently equal to their defaults. */
public interface NativeEntityDataAccess {
    List<SynchedEntityData.DataValue<?>> meldrite$allValues();
}
