package dev.meldrite.v1201.compat;

import net.minecraft.nbt.CompoundTag;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataContainer;

public interface NativeBlockEntityPersistentDataAccess {
    CraftPersistentDataContainer meldrite$getPersistentDataContainer();
    void meldrite$loadPersistentData(CompoundTag values);
}
