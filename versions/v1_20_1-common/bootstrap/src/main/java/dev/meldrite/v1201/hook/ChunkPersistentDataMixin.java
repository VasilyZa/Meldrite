package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeChunkPersistentDataAccess;
import dev.meldrite.v1201.compat.NativeChunkPopulationAccess;
import dev.meldrite.v1201.compat.NativeBlockPopulation;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataContainer;
import org.bukkit.craftbukkit.v1_20_R1.persistence.CraftPersistentDataTypeRegistry;
import org.bukkit.craftbukkit.v1_20_R1.persistence.DirtyCraftPersistentDataContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkAccess.class)
public abstract class ChunkPersistentDataMixin implements NativeChunkPersistentDataAccess, NativeChunkPopulationAccess {
    @Unique private static final CraftPersistentDataTypeRegistry MELDRITE_TYPES = new CraftPersistentDataTypeRegistry();
    public DirtyCraftPersistentDataContainer persistentDataContainer = new DirtyCraftPersistentDataContainer(MELDRITE_TYPES);
    @Unique private int meldrite$legacyPopulationState;

    @Override public int meldrite$getLegacyPopulationState() { return meldrite$legacyPopulationState; }

    @Override public void meldrite$setLegacyPopulationState(int state) {
        if (state < NativeBlockPopulation.COMPLETE || state > NativeBlockPopulation.FAILED) {
            throw new IllegalArgumentException("INVALID_LEGACY_POPULATION_STATE " + state);
        }
        if (meldrite$legacyPopulationState == state) return;
        meldrite$legacyPopulationState = state;
        ((ChunkAccess) (Object) this).setUnsaved(true);
    }

    @Override public CraftPersistentDataContainer meldrite$getPersistentDataContainer() {
        if (persistentDataContainer == null) throw new IllegalStateException("CHUNK_PERSISTENT_DATA_CONTAINER_MISSING");
        return persistentDataContainer;
    }

    @Override public void meldrite$loadPersistentData(CompoundTag values) {
        meldrite$getPersistentDataContainer().putAll(values);
    }

    @Inject(method = "isUnsaved", at = @At("RETURN"), cancellable = true)
    private void meldrite$persistentDataNeedsSaving(CallbackInfoReturnable<Boolean> callback) {
        if (persistentDataContainer.dirty()) callback.setReturnValue(true);
    }

    @Inject(method = "setUnsaved", at = @At("RETURN"))
    private void meldrite$persistentDataSaved(boolean needsSaving, CallbackInfo callback) {
        if (!needsSaving) persistentDataContainer.dirty(false);
    }
}
