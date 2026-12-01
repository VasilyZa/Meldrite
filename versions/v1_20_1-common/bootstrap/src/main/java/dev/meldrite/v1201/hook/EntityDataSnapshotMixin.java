package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntityDataAccess;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReadWriteLock;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(SynchedEntityData.class)
public abstract class EntityDataSnapshotMixin implements NativeEntityDataAccess {
    @Shadow @Final private Int2ObjectMap<SynchedEntityData.DataItem<?>> itemsById;
    @Shadow @Final private ReadWriteLock lock;

    @Override
    public List<SynchedEntityData.DataValue<?>> meldrite$allValues() {
        lock.readLock().lock();
        try {
            var values = new ArrayList<SynchedEntityData.DataValue<?>>(itemsById.size());
            for (var item : itemsById.values()) values.add(item.value());
            return List.copyOf(values);
        } finally {
            lock.readLock().unlock();
        }
    }
}
