package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntityAccess;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class EntityLimitedRegionOwnershipMixin implements NativeLimitedRegionEntityAccess {
    @Unique private volatile NativeLimitedRegionEntities meldrite$generationEntityOwner;
    @Unique private boolean meldrite$generationMounting;
    @Unique private boolean meldrite$generationDismounting;
    @Unique private boolean meldrite$generationRemoving;
    @Shadow private EntityInLevelCallback levelCallback;
    @Shadow protected abstract void unsetRemoved();

    @Override
    public void meldrite$restoreGenerationRemoval() {
        unsetRemoved();
    }

    @Override
    public EntityInLevelCallback meldrite$generationLevelCallback() {
        return levelCallback;
    }

    @Override
    public NativeLimitedRegionEntities meldrite$generationEntityOwner() {
        return meldrite$generationEntityOwner;
    }

    @Override
    public void meldrite$generationEntityOwner(NativeLimitedRegionEntities owner) {
        Objects.requireNonNull(owner, "owner");
        if (meldrite$generationEntityOwner != null && meldrite$generationEntityOwner != owner) {
            throw new IllegalStateException("GENERATION_ENTITY_OWNER_REASSIGNMENT");
        }
        meldrite$generationEntityOwner = owner;
    }

    @WrapOperation(method = "<init>(Lnet/minecraft/world/entity/EntityType;Lnet/minecraft/world/level/Level;)V",
            at = @At(value = "INVOKE", target =
                    "Lnet/minecraft/world/entity/EntityType;getDimensions()Lnet/minecraft/world/entity/EntityDimensions;"),
            require = 1, allow = 1)
    private EntityDimensions meldrite$captureGenerationOwner(EntityType<?> type, Operation<EntityDimensions> original) {
        // Type and level are installed here, before virtual data setup and Forge construction/capability callbacks.
        NativeLimitedRegionEntities.capture((Entity) (Object) this);
        return original.call(type);
    }

    @WrapMethod(method = "startRiding(Lnet/minecraft/world/entity/Entity;Z)Z", require = 1)
    private boolean meldrite$guardGenerationMount(Entity vehicle, boolean force, Operation<Boolean> original) {
        Entity entity = (Entity) (Object) this;
        if (!NativeLimitedRegionEntities.guardRelation(entity, vehicle)) return original.call(vehicle, force);
        if (meldrite$generationMounting || entity.isRemoved() || vehicle.isRemoved()) {
            NativeLimitedRegionEntities.rejectOwnedCallback(entity, "reentrant or removed mount");
        }
        meldrite$generationMounting = true;
        try { return original.call(vehicle, force); }
        finally { meldrite$generationMounting = false; }
    }

    @WrapMethod(method = "removeVehicle", require = 1)
    private void meldrite$guardGenerationDismount(Operation<Void> original) {
        Entity entity = (Entity) (Object) this;
        if (!NativeLimitedRegionEntities.guardRelation(entity, entity.getVehicle())) {
            original.call();
            return;
        }
        if (meldrite$generationDismounting) NativeLimitedRegionEntities.rejectOwnedCallback(entity, "reentrant dismount");
        meldrite$generationDismounting = true;
        try { original.call(); }
        finally { meldrite$generationDismounting = false; }
    }

    @Inject(method = {"addPassenger", "removePassenger"}, at = @At("HEAD"), require = 1)
    private void meldrite$guardGenerationPassenger(Entity passenger, CallbackInfo ci) {
        NativeLimitedRegionEntities.guardRelation((Entity) (Object) this, passenger);
    }

    @Inject(method = "addPassenger", at = @At("HEAD"), require = 1)
    private void meldrite$guardGenerationRemovedPassenger(Entity passenger, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (NativeLimitedRegionEntities.owner(entity) != null && (entity.isRemoved() || passenger.isRemoved())) {
            NativeLimitedRegionEntities.rejectOwnedCallback(entity, "removed passenger");
        }
    }

    @WrapMethod(method = "setRemoved", require = 1)
    private void meldrite$guardGenerationRemoval(Entity.RemovalReason reason, Operation<Void> original) {
        Entity entity = (Entity) (Object) this;
        if (NativeLimitedRegionEntities.owner(entity) == null) {
            original.call(reason);
            return;
        }
        NativeLimitedRegionEntities.guardRemoval(entity);
        if (meldrite$generationRemoving) NativeLimitedRegionEntities.rejectOwnedCallback(entity, "reentrant removal");
        meldrite$generationRemoving = true;
        try { original.call(reason); }
        finally { meldrite$generationRemoving = false; }
    }

    @Inject(method = "setLevelCallback", at = @At("HEAD"), require = 1)
    private void meldrite$guardGenerationLevelCallback(EntityInLevelCallback callback, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (NativeLimitedRegionEntities.guardMutation(entity) && callback != EntityInLevelCallback.NULL) {
            NativeLimitedRegionEntities.rejectOwnedCallback(entity, "level callback");
        }
    }

    @Inject(method = "gameEvent(Lnet/minecraft/world/level/gameevent/GameEvent;Lnet/minecraft/world/entity/Entity;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$isolateGenerationGameEvent(GameEvent event, Entity source, CallbackInfo ci) {
        Entity entity = (Entity) (Object) this;
        if (NativeLimitedRegionEntities.guardMutation(entity)) {
            NativeLimitedRegionEntities.guardRelation(entity, source);
            ci.cancel();
        }
    }

    @Inject(method = "playSound(Lnet/minecraft/sounds/SoundEvent;FF)V", at = @At("HEAD"),
            cancellable = true, require = 1)
    private void meldrite$isolateGenerationSound(SoundEvent sound, float volume, float pitch, CallbackInfo ci) {
        if (NativeLimitedRegionEntities.guardMutation((Entity) (Object) this)) ci.cancel();
    }

    @WrapOperation(method = "refreshDimensions", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/level/Level;findFreePosition(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/shapes/VoxelShape;Lnet/minecraft/world/phys/Vec3;DDD)Ljava/util/Optional;"),
            require = 1, allow = 1)
    private Optional<Vec3> meldrite$isolateGenerationResizeSearch(Level level, Entity entity, VoxelShape shape,
            Vec3 position, double width, double height, double depth, Operation<Optional<Vec3>> original) {
        if (NativeLimitedRegionEntities.guardMutation(entity)) return Optional.empty();
        return original.call(level, entity, shape, position, width, height, depth);
    }

    @Inject(method = "saveWithoutId", at = @At("HEAD"), require = 1)
    private void meldrite$claimGenerationSave(CallbackInfoReturnable<net.minecraft.nbt.CompoundTag> ci) {
        NativeLimitedRegionEntities.claimSerialization((Entity) (Object) this);
    }

    @Inject(method = {"setPosRaw", "setYRot", "setXRot", "setUUID", "setId", "setPose",
            "setDeltaMovement(Lnet/minecraft/world/phys/Vec3;)V",
            "onSyncedDataUpdated(Lnet/minecraft/network/syncher/EntityDataAccessor;)V",
            "load"}, at = @At("HEAD"), require = 1)
    private void meldrite$guardGenerationMutation(CallbackInfo ci) {
        NativeLimitedRegionEntities.guardMutation((Entity) (Object) this);
    }
}
