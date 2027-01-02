package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeEntitySpawnEvents;
import dev.meldrite.v1201.compat.NativeEntitySectionAccess;
import dev.meldrite.v1201.compat.NativeLimitedRegionLiveEntities;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.EntityLookup;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PersistentEntitySectionManager.class)
public abstract class EntitySpawnEventsMixin implements NativeEntitySectionAccess {
    @Shadow public abstract boolean isLoaded(UUID uuid);
    @Shadow @Final private EntitySectionStorage<?> sectionStorage;
    @Shadow @Final private EntityLookup<?> visibleEntityStorage;

    @Override public EntitySectionStorage<?> meldrite$generationEntitySections() {
        return sectionStorage;
    }

    @Override public int meldrite$visibleEntityCount() { return visibleEntityStorage.count(); }

    @Inject(method = {"autoSave", "saveAll"}, at = @At("HEAD"), require = 2)
    private void meldrite$guardFailedGenerationEdits(CallbackInfo callback) {
        NativeLimitedRegionLiveEntities.requireEntitySave((PersistentEntitySectionManager<?>) (Object) this);
    }

    @Inject(method = "storeChunkSections", at = @At("HEAD"), require = 1)
    private void meldrite$guardGenerationEntityStorage(long chunk, Consumer<?> consumer,
            CallbackInfoReturnable<Boolean> callback) {
        NativeLimitedRegionLiveEntities.requireEntitySave((PersistentEntitySectionManager<?>) (Object) this);
    }

    @WrapMethod(method = "addEntity(Lnet/minecraft/world/level/entity/EntityAccess;Z)Z", require = 1)
    private boolean meldrite$insertionScope(EntityAccess entity, boolean loadedFromDisk, Operation<Boolean> original) {
        return NativeEntitySpawnEvents.insert(entity, loadedFromDisk, () -> original.call(entity, loadedFromDisk));
    }

    @WrapMethod(method = "addEntityUuid", require = 1)
    private boolean meldrite$spawnBeforeRegistration(EntityAccess entity, Operation<Boolean> original) {
        // Forge reaches this boundary after EntityJoinLevelEvent. Duplicate UUIDs retain native rejection.
        if (isLoaded(entity.getUUID())) return original.call(entity);
        return NativeEntitySpawnEvents.register(entity, () -> original.call(entity));
    }
}
