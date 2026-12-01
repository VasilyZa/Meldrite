package dev.meldrite.v1201.forge.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.ForgeEntityTeleport;
import dev.meldrite.v1201.compat.NativeEntityTeleport;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityAccess;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.LevelCallback;
import net.minecraftforge.common.util.ITeleporter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Forge's travel gate and ITeleporter callback in the native call chain. */
@Mixin(Entity.class)
public abstract class EntityTeleportFacadeMixin {
    @Inject(method = "setLevel", at = @At("TAIL"), require = 1)
    private void meldrite$rebindSameEntity(Level world, CallbackInfo callback) {
        NativeEntityTeleport.nativeEntityWorldChanged((Entity) (Object) this);
    }

    @WrapMethod(method = "changeDimension(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;",
            remap = false, require = 1)
    private Entity meldrite$finishNativeTransfer(ServerLevel world, ITeleporter teleporter, Operation<Entity> original) {
        Entity source = (Entity) (Object) this;
        if (!(source.level() instanceof ServerLevel sourceWorld)) {
            return original.call(world, teleporter);
        }
        try (var scope = NativeEntityTeleport.beginWorldTransfer(sourceWorld, world)) {
            if (source instanceof ServerPlayer || sourceWorld == world) return original.call(world, teleporter);
            try (var transfer = ForgeEntityTeleport.begin(source, world)) {
                return transfer.placed(original.call(world, teleporter));
            }
        }
    }

    @WrapOperation(method = "changeDimension(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;",
            remap = false, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;removeAfterChangingDimensions()V", remap = true), require = 1)
    private void meldrite$deferSourceRemoval(Entity source, Operation<Void> original) {
        ForgeEntityTeleport.removeAfterPlacement(source, original);
    }

    @WrapMethod(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", require = 1)
    private boolean meldrite$directTeleport(ServerLevel world, double x, double y, double z,
            Set<RelativeMovement> movement, float yaw, float pitch, Operation<Boolean> original) {
        Entity source = (Entity) (Object) this;
        if (!(source.level() instanceof ServerLevel sourceWorld)) {
            return original.call(world, x, y, z, movement, yaw, pitch);
        }
        try (var scope = NativeEntityTeleport.beginWorldTransfer(sourceWorld, world)) {
            if (source instanceof ServerPlayer || sourceWorld == world) return original.call(world, x, y, z, movement, yaw, pitch);
            try (var transfer = ForgeEntityTeleport.begin(source, world)) {
                return transfer.completed(original.call(world, x, y, z, movement, yaw, pitch));
            }
        }
    }

    @WrapOperation(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;setRemoved(Lnet/minecraft/world/entity/Entity$RemovalReason;)V"), require = 1)
    private void meldrite$deferDirectRemoval(Entity source, Entity.RemovalReason reason, Operation<Void> original) {
        ForgeEntityTeleport.removeForDirectTeleport(source, reason, original);
    }

    /** Forge overrides the two-argument entry point on players. */
    @Mixin(ServerPlayer.class)
    public static abstract class Player {
        @WrapMethod(method = "changeDimension(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraftforge/common/util/ITeleporter;)Lnet/minecraft/world/entity/Entity;",
                remap = false, require = 1)
        private Entity meldrite$protectPlayerTransfer(ServerLevel world, ITeleporter teleporter, Operation<Entity> original) {
            if (!NativeEntityTeleport.canEnter(world)) return null;
            ServerPlayer player = (ServerPlayer) (Object) this;
            try (var scope = NativeEntityTeleport.beginWorldTransfer(player.serverLevel(), world)) {
                return original.call(world, teleporter);
            }
        }
    }

    /** Also covers Mod overrides which throw after changing their added-to-world state. */
    @Mixin(targets = "net.minecraft.server.level.ServerLevel$EntityCallbacks")
    public static abstract class RemovalCallbacks {
        @WrapOperation(method = "onTrackingEnd(Lnet/minecraft/world/entity/Entity;)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;onRemovedFromWorld()V", remap = false),
                require = 1)
        private void meldrite$removedFromWorld(Entity entity, Operation<Void> original) {
            if (!NativeEntityTeleport.removalInProgress(entity)) {
                original.call(entity);
                return;
            }
            NativeEntityTeleport.removalCallback(entity, () -> {
                try { original.call(entity); }
                finally { ((RemovalState) entity).meldrite$setAddedToWorld(false); }
            });
        }

        @WrapOperation(method = "onTrackingEnd(Lnet/minecraft/world/entity/Entity;)V",
                at = @At(value = "INVOKE", target = "Lnet/minecraftforge/eventbus/api/IEventBus;post(Lnet/minecraftforge/eventbus/api/Event;)Z",
                        remap = false), require = 1)
        private boolean meldrite$leaveEvent(net.minecraftforge.eventbus.api.IEventBus bus,
                net.minecraftforge.eventbus.api.Event event, Operation<Boolean> original) {
            var leave = (net.minecraftforge.event.entity.EntityLeaveLevelEvent) event;
            boolean[] result = { false };
            NativeEntityTeleport.removalCallback(leave.getEntity(), () -> result[0] = original.call(bus, event));
            return result[0];
        }
    }

    @Mixin(Entity.class)
    public interface RemovalState {
        @Accessor(value = "isAddedToWorld", remap = false)
        void meldrite$setAddedToWorld(boolean added);

        @Invoker("setLevel")
        void meldrite$setLevel(Level world);
    }

    /** Keeps native UUID, section and visible indexes consistent when tracking callbacks fail. */
    @Mixin(targets = "net.minecraft.world.level.entity.PersistentEntitySectionManager")
    public static abstract class RemovalTracking implements ForgeEntityTeleport.EntityRegistration {
        @Shadow @Final private EntitySectionStorage<Entity> sectionStorage;
        @Shadow public abstract boolean isLoaded(UUID uuid);

        @Override
        public boolean meldrite$contains(Entity entity) {
            if (!isLoaded(entity.getUUID())) return false;
            var section = sectionStorage.getSection(SectionPos.asLong(entity.blockPosition()));
            return section != null && section.getEntities().anyMatch(candidate -> candidate == entity);
        }

        @WrapOperation(method = "stopTracking", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/level/entity/LevelCallback;onTrackingEnd(Ljava/lang/Object;)V"), require = 1)
        private void meldrite$trackingEnd(LevelCallback<?> callbacks, Object entity,
                Operation<Void> original) {
            NativeEntityTeleport.removalCallback((EntityAccess) entity, () -> original.call(callbacks, entity));
        }

        @WrapOperation(method = "stopTicking", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/level/entity/LevelCallback;onTickingEnd(Ljava/lang/Object;)V"), require = 1)
        private void meldrite$tickingEnd(LevelCallback<?> callbacks, Object entity,
                Operation<Void> original) {
            NativeEntityTeleport.removalCallback((EntityAccess) entity, () -> original.call(callbacks, entity));
        }
    }

    @Mixin(targets = "net.minecraft.world.level.entity.PersistentEntitySectionManager$Callback")
    public static abstract class RemovalDestroyed {
        @WrapOperation(method = "onRemove", at = @At(value = "INVOKE",
                target = "Lnet/minecraft/world/level/entity/LevelCallback;onDestroyed(Ljava/lang/Object;)V"), require = 1)
        private void meldrite$destroyed(LevelCallback<?> callbacks, Object entity,
                Operation<Void> original) {
            NativeEntityTeleport.removalCallback((EntityAccess) entity, () -> original.call(callbacks, entity));
        }
    }
}
