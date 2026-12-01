package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeLimitedRegionChunkAccess;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import dev.meldrite.v1201.compat.NativeLimitedRegionStorage;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ProtoChunk.class)
public abstract class ProtoChunkLimitedRegionEntitiesMixin implements NativeLimitedRegionChunkAccess {
    @Shadow @Final @Mutable private List<CompoundTag> entities;
    @Unique private boolean meldrite$entitiesDelivered;

    @Override public boolean meldrite$entitiesDelivered() { return meldrite$entitiesDelivered; }
    @Override public void meldrite$entitiesDelivered(boolean delivered) { meldrite$entitiesDelivered = delivered; }
    @Override public void meldrite$replaceGenerationEntities(List<CompoundTag> replacement) { entities = replacement; }

    @Inject(method = "addEntity(Lnet/minecraft/world/entity/Entity;)V", at = @At("HEAD"), require = 1)
    private void meldrite$guardUnstagedEntity(Entity entity, CallbackInfo callback) {
        entity.getSelfAndPassengers().forEach(NativeLimitedRegionEntities::guardLiveInsertion);
    }

    @WrapMethod(method = "addEntity(Lnet/minecraft/nbt/CompoundTag;)V", require = 1)
    private void meldrite$appendEntity(CompoundTag tag, Operation<Void> original) {
        synchronized (NativeLimitedRegionStorage.LOCK) {
            if (meldrite$entitiesDelivered) {
                throw new IllegalStateException("GENERATION_ENTITY_STORAGE_ALREADY_DELIVERED");
            }
            // The native method must read the current list after acquiring the publication lock.
            original.call(tag);
        }
    }

    @WrapMethod(method = "setStatus(Lnet/minecraft/world/level/chunk/ChunkStatus;)V", require = 1)
    private void meldrite$advanceStatus(ChunkStatus status, Operation<Void> original) {
        synchronized (NativeLimitedRegionStorage.LOCK) {
            original.call(status);
        }
    }
}
