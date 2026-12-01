package dev.meldrite.v1201.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataTypeRegistry;
import org.bukkit.craftbukkit.v1_20_R1.persistence.DirtyCraftPersistentDataContainer;

/** Uses the dimension's native saved-data storage, including save=false semantics. */
public final class NativeWorldPersistentData extends SavedData {
    private final DirtyCraftPersistentDataContainer container =
            new DirtyCraftPersistentDataContainer(new CraftPersistentDataTypeRegistry());

    public static DirtyCraftPersistentDataContainer get(ServerLevel world) {
        return world.getDataStorage().computeIfAbsent(NativeWorldPersistentData::load,
                NativeWorldPersistentData::new, "meldrite_bukkit").container;
    }

    private static NativeWorldPersistentData load(CompoundTag tag) {
        var data = new NativeWorldPersistentData();
        data.container.putAll(tag.getCompound("BukkitValues"));
        data.container.dirty(false);
        return data;
    }

    @Override public boolean isDirty() { return super.isDirty() || container.dirty(); }

    @Override public CompoundTag save(CompoundTag tag) {
        tag.put("BukkitValues", container.toTagCompound());
        return tag;
    }

    @Override public void setDirty(boolean dirty) {
        super.setDirty(dirty);
        if (!dirty) container.dirty(false);
    }
}
