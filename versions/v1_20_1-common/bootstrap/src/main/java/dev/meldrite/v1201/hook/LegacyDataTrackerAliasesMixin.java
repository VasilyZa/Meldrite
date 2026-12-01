package dev.meldrite.v1201.hook;

import org.spongepowered.asm.mixin.Mixin;

import java.util.List;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;

/** DataWatcher short names retained by older Bukkit NMS adapters. */
@Mixin(SynchedEntityData.class)
public abstract class LegacyDataTrackerAliasesMixin {
    public <T> T a(EntityDataAccessor<T> key) {
        return ((SynchedEntityData) (Object) this).get(key);
    }

    public <T> void a(EntityDataAccessor<T> key, T value) {
        ((SynchedEntityData) (Object) this).set(key, value);
    }

    public List<?> packAll() {
        return ((dev.meldrite.v1201.compat.NativeEntityDataAccess) this).meldrite$allValues();
    }
}
