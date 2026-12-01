package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.EntitySpawnReasonAccess;
import dev.meldrite.v1201.compat.WorldBukkitAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntitySpawnReasonMixin implements EntitySpawnReasonAccess {
    @Unique private static final org.slf4j.Logger MELDRITE_SPAWN_LOGGER = com.mojang.logging.LogUtils.getLogger();
    @Unique private SpawnReason meldrite$spawnReason = SpawnReason.DEFAULT;
    @Unique private String meldrite$serializedSpawnReason = SpawnReason.DEFAULT.name();
    @Unique private boolean meldrite$fromMobSpawner;
    @Unique private Origin meldrite$origin;
    @Unique private CompoundTag meldrite$unresolvedOrigin;

    @Override public SavedState meldrite$exportSpawnState() {
        return new SavedState(meldrite$spawnReason, meldrite$serializedSpawnReason,
                meldrite$fromMobSpawner, meldrite$origin, meldrite$unresolvedOrigin);
    }
    @Override public void meldrite$importSpawnState(SavedState state) {
        java.util.Objects.requireNonNull(state, "state");
        meldrite$spawnReason = java.util.Objects.requireNonNull(state.reason(), "reason");
        meldrite$serializedSpawnReason = java.util.Objects.requireNonNull(state.serializedReason(), "serializedReason");
        meldrite$fromMobSpawner = state.fromMobSpawner();
        meldrite$origin = state.origin();
        meldrite$unresolvedOrigin = state.unresolvedOrigin() == null ? null : state.unresolvedOrigin().copy();
    }
    @Override public SpawnReason meldrite$spawnReason() { return meldrite$spawnReason; }
    @Override public void meldrite$spawnReason(SpawnReason reason) {
        meldrite$spawnReason = java.util.Objects.requireNonNull(reason);
        meldrite$serializedSpawnReason = reason.name();
    }
    @Override public boolean meldrite$fromMobSpawner() { return meldrite$fromMobSpawner; }
    @Override public void meldrite$markFromMobSpawner() { meldrite$fromMobSpawner = true; }
    @Override public Origin meldrite$origin() {
        if (meldrite$unresolvedOrigin != null) throw new IllegalStateException("UNRESOLVED_ENTITY_ORIGIN");
        return meldrite$origin;
    }
    @Override public void meldrite$origin(Origin origin) {
        meldrite$origin = origin;
        meldrite$unresolvedOrigin = null;
    }

    @Override public void meldrite$recordOrigin() {
        if (meldrite$origin != null || meldrite$unresolvedOrigin != null) return;
        Entity entity = (Entity) (Object) this;
        var world = entity.level() instanceof WorldBukkitAccess access ? access.meldrite$getBukkitWorld() : null;
        meldrite$origin = new Origin(entity.position(), world == null ? null : world.getUID(), entity.level().dimension().location());
    }

    @Inject(method = "saveWithoutId", at = @At("RETURN"), require = 1)
    private void meldrite$saveSpawnState(CompoundTag input, CallbackInfoReturnable<CompoundTag> result) {
        CompoundTag nbt = result.getReturnValue();
        nbt.putString("Paper.SpawnReason", meldrite$serializedSpawnReason);
        nbt.putBoolean("Paper.FromMobSpawner", meldrite$fromMobSpawner);
        if (meldrite$unresolvedOrigin != null) {
            for (String key : meldrite$unresolvedOrigin.getAllKeys()) nbt.put(key, meldrite$unresolvedOrigin.get(key).copy());
            return;
        }
        if (meldrite$origin == null) return;
        var position = meldrite$origin.position();
        var coordinates = new ListTag();
        coordinates.add(DoubleTag.valueOf(position.x));
        coordinates.add(DoubleTag.valueOf(position.y));
        coordinates.add(DoubleTag.valueOf(position.z));
        nbt.put("Paper.Origin", coordinates);
        var worldId = meldrite$origin.worldId();
        if (worldId == null) {
            Entity entity = (Entity) (Object) this;
            if (meldrite$origin.dimension().equals(entity.level().dimension().location())
                    && entity.level() instanceof WorldBukkitAccess access && access.meldrite$getBukkitWorld() != null) {
                worldId = access.meldrite$getBukkitWorld().getUID();
                meldrite$origin = new Origin(position, worldId, meldrite$origin.dimension());
            }
        }
        if (worldId != null) nbt.putUUID("Paper.OriginWorld", worldId);
        nbt.putString("Meldrite.OriginDimension", meldrite$origin.dimension().toString());
    }

    @Inject(method = "load", at = @At("TAIL"), require = 1)
    private void meldrite$loadSpawnState(CompoundTag nbt, CallbackInfo result) {
        meldrite$fromMobSpawner = nbt.getBoolean("Paper.FromMobSpawner");
        meldrite$spawnReason(meldrite$fromMobSpawner ? SpawnReason.SPAWNER : SpawnReason.DEFAULT);
        Entity entity = (Entity) (Object) this;
        if (nbt.contains("Paper.SpawnReason", Tag.TAG_STRING)) {
            meldrite$serializedSpawnReason = nbt.getString("Paper.SpawnReason");
            try {
                meldrite$spawnReason = SpawnReason.valueOf(meldrite$serializedSpawnReason);
            } catch (IllegalArgumentException unknownReason) {
                MELDRITE_SPAWN_LOGGER.warn("UNKNOWN_ENTITY_SPAWN_REASON entity={} reason={} fallback={}; preserving saved value",
                        entity.getUUID(), meldrite$serializedSpawnReason, meldrite$spawnReason);
            }
        }
        meldrite$origin = null;
        meldrite$unresolvedOrigin = null;
        if (!nbt.contains("Paper.Origin") && !nbt.contains("Paper.OriginWorld")
                && !nbt.contains("Meldrite.OriginDimension")) return;
        try {
            meldrite$origin = meldrite$readOrigin(nbt, entity);
        } catch (IllegalArgumentException invalidOrigin) {
            meldrite$unresolvedOrigin = new CompoundTag();
            for (String key : java.util.List.of("Paper.Origin", "Paper.OriginWorld", "Meldrite.OriginDimension")) {
                if (nbt.contains(key)) meldrite$unresolvedOrigin.put(key, nbt.get(key).copy());
            }
            MELDRITE_SPAWN_LOGGER.warn("INVALID_ENTITY_ORIGIN entity={}; preserving saved fields", entity.getUUID(), invalidOrigin);
        }
    }

    @Unique private static Origin meldrite$readOrigin(CompoundTag nbt, Entity entity) {
        var coordinates = nbt.getList("Paper.Origin", Tag.TAG_DOUBLE);
        if (coordinates.size() != 3) throw new IllegalArgumentException("INVALID_ENTITY_ORIGIN_COORDINATES");
        var position = new Vec3(coordinates.getDouble(0), coordinates.getDouble(1), coordinates.getDouble(2));
        if (!Double.isFinite(position.x) || !Double.isFinite(position.y) || !Double.isFinite(position.z)) {
            throw new IllegalArgumentException("NONFINITE_ENTITY_ORIGIN");
        }
        var dimension = entity.level().dimension().location();
        if (nbt.contains("Meldrite.OriginDimension")) {
            if (!nbt.contains("Meldrite.OriginDimension", Tag.TAG_STRING)) throw new IllegalArgumentException("INVALID_ENTITY_ORIGIN_DIMENSION");
            dimension = ResourceLocation.tryParse(nbt.getString("Meldrite.OriginDimension"));
            if (dimension == null) throw new IllegalArgumentException("INVALID_ENTITY_ORIGIN_DIMENSION");
        }
        if (nbt.contains("Paper.OriginWorld") && !nbt.hasUUID("Paper.OriginWorld")) {
            throw new IllegalArgumentException("INVALID_ENTITY_ORIGIN_WORLD");
        }
        var worldId = nbt.hasUUID("Paper.OriginWorld") ? nbt.getUUID("Paper.OriginWorld") : null;
        return new Origin(position, worldId, dimension);
    }
}
