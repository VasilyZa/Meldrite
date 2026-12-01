package dev.meldrite.v1201.compat;

import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraft.nbt.CompoundTag;

public interface EntitySpawnReasonAccess {
    record Origin(Vec3 position, UUID worldId, ResourceLocation dimension) { }
    record SavedState(SpawnReason reason, String serializedReason, boolean fromMobSpawner,
            Origin origin, CompoundTag unresolvedOrigin) { }

    SavedState meldrite$exportSpawnState();
    void meldrite$importSpawnState(SavedState state);
    SpawnReason meldrite$spawnReason();
    void meldrite$spawnReason(SpawnReason reason);
    boolean meldrite$fromMobSpawner();
    void meldrite$markFromMobSpawner();
    Origin meldrite$origin();
    void meldrite$origin(Origin origin);
    void meldrite$recordOrigin();
}
