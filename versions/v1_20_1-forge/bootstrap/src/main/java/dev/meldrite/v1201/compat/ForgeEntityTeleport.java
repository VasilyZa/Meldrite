package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.forge.hook.EntityTeleportFacadeMixin.RemovalState;
import dev.meldrite.v1201.hook.ServerWorldPaperAccessMixin;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Associates Forge's placement callback with the actual destination insertion. */
public final class ForgeEntityTeleport {
    private static final ThreadLocal<Transfer> CURRENT = new ThreadLocal<>();

    private ForgeEntityTeleport() { }

    public interface EntityRegistration {
        boolean meldrite$contains(Entity entity);
    }

    private static boolean registered(ServerLevel world, Entity entity) {
        return ((EntityRegistration) ((ServerWorldPaperAccessMixin) world).meldrite$entityManager())
                .meldrite$contains(entity);
    }

    public static Transfer begin(Entity source, ServerLevel destination) {
        NativeEntityExtensions.requireThread(source);
        NativeEntityExtensions.requireThread(destination);
        return new Transfer(source, destination);
    }

    public static boolean insert(ServerLevel world, Entity replacement, Operation<Boolean> original) {
        Transfer transfer = CURRENT.get();
        while (transfer != null && !transfer.matches(world, replacement)) transfer = transfer.parent;
        if (transfer == null) return original.call(replacement);
        if (transfer.inserted != null && transfer.inserted != replacement) {
            throw new IllegalStateException("FORGE_TELEPORT_REBOUND_TWICE");
        }
        // Remember even rejected or partially registered candidates for independent cleanup.
        transfer.inserted = replacement;
        if (replacement == transfer.source) NativeEntityTeleport.nativeEntityWorldChanged(replacement);
        else NativeEntityTeleport.beforeDimensionInsert(transfer.source, replacement);
        return NativeEntitySpawnEvents.withoutEvent(replacement, () -> original.call(replacement));
    }

    public static void removeForDirectTeleport(Entity source, Entity.RemovalReason reason, Operation<Void> original) {
        Transfer transfer = CURRENT.get();
        if (transfer != null && transfer.source == source
                && reason == Entity.RemovalReason.CHANGED_DIMENSION) {
            transfer.removal = () -> original.call(source, reason);
        } else {
            original.call(source, reason);
        }
    }

    public static void removeAfterPlacement(Entity source, Operation<Void> original) {
        Transfer transfer = CURRENT.get();
        if (transfer != null && transfer.source == source) {
            transfer.removal = () -> original.call(source);
        } else {
            original.call(source);
        }
    }

    private static Throwable cleanup(Throwable failure, Runnable operation) {
        try {
            operation.run();
        } catch (RuntimeException | Error caught) {
            if (failure == null) return caught;
            if (failure != caught) failure.addSuppressed(caught);
        }
        return failure;
    }

    public static final class Transfer implements AutoCloseable {
        private final Transfer parent;
        private final Entity source;
        private final ServerLevel sourceWorld;
        private final ServerLevel destination;
        private final Vec3 position;
        private final Vec3 velocity;
        private final float yaw;
        private final float pitch;
        private final float headYaw;
        private final boolean registered;
        private final NativeEntityExtensions.DimensionBinding binding;
        private final NativeEntityTeleport.Removal removalScope;
        private Entity inserted;
        private Runnable removal;
        private boolean committed;
        private boolean restoring;

        private Transfer(Entity source, ServerLevel destination) {
            this.parent = CURRENT.get();
            this.source = source;
            this.sourceWorld = (ServerLevel) source.level();
            this.destination = destination;
            this.position = source.position();
            this.velocity = source.getDeltaMovement();
            this.yaw = source.getYRot();
            this.pitch = source.getXRot();
            this.headYaw = source.getYHeadRot();
            this.registered = registered(sourceWorld, source);
            this.binding = NativeEntityExtensions.beginDimensionBinding(source);
            this.removalScope = NativeEntityTeleport.beginRemoval(source);
            CURRENT.set(this);
        }

        private boolean matches(ServerLevel world, Entity replacement) {
            return !restoring && world == destination && replacement.level() == world
                    && !(replacement instanceof ServerPlayer)
                    && source.getUUID().equals(replacement.getUUID());
        }

        private boolean present(Entity entity) {
            return entity.level() == destination && !entity.isRemoved()
                    && entity.isAddedToWorld() && registered(destination, entity);
        }

        public Entity placed(Entity result) {
            if (result == null) return null;
            if (result != inserted) {
                if (present(result)) throw new IllegalStateException("FORGE_TELEPORT_INSERTION_UNOBSERVED");
                return null;
            }
            committed = present(result);
            return committed ? result : null;
        }

        public boolean completed(boolean result) {
            committed = result && inserted != null && present(inserted);
            return committed;
        }

        private void restoreSource() {
            if (source.isRemoved() && source.getRemovalReason() != Entity.RemovalReason.CHANGED_DIMENSION) {
                throw new IllegalStateException("FORGE_TELEPORT_SOURCE_DESTROYED");
            }
            restoring = true;
            boolean attachedToSource = source.level() == sourceWorld && !source.isRemoved()
                    && (!registered || registered(sourceWorld, source));
            if (!attachedToSource) {
                if (!source.isRemoved() && registered((ServerLevel) source.level(), source)) {
                    source.setRemoved(Entity.RemovalReason.CHANGED_DIMENSION);
                }
                // CHANGED_DIMENSION preserves the original Capability provider and LazyOptional.
                source.revive();
                ((RemovalState) source).meldrite$setLevel(sourceWorld);
            }
            source.moveTo(position.x, position.y, position.z, yaw, pitch);
            source.setYHeadRot(headYaw);
            source.setDeltaMovement(velocity);
            NativeEntityTeleport.nativeEntityWorldChanged(source);
            if (registered && !registered(sourceWorld, source)) {
                sourceWorld.addDuringTeleport(source);
                if (source.level() != sourceWorld || source.isRemoved()
                        || !source.isAddedToWorld() || !registered(sourceWorld, source)) {
                    throw new IllegalStateException("FORGE_TELEPORT_SOURCE_REINSERT_REJECTED");
                }
            }
        }

        private void discardCandidate() {
            try (var scope = NativeEntityTeleport.beginRemoval(inserted)) {
                inserted.discard();
            }
        }

        @Override
        public void close() {
            Throwable failure = null;
            try {
                if (committed) {
                    if (inserted != source && removal != null) {
                        failure = cleanup(failure, removal);
                        // An override can fail before invoking the final native removal method.
                        if (!source.isRemoved() || registered(sourceWorld, source)) {
                            failure = cleanup(failure, () -> source.setRemoved(Entity.RemovalReason.CHANGED_DIMENSION));
                        }
                    }
                } else {
                    failure = cleanup(failure, this::restoreSource);
                    if (inserted != null && inserted != source) {
                        failure = cleanup(failure, () -> NativeEntityTeleport.dimensionInsertRejected(source, inserted));
                        failure = cleanup(failure, this::discardCandidate);
                    }
                }
                failure = cleanup(failure, binding::close);
                failure = cleanup(failure, () -> NativeEntitySchedulerLifecycle.dimensionTransferCompleted(source));
                failure = cleanup(failure, removalScope::close);
            } finally {
                if (parent == null) CURRENT.remove(); else CURRENT.set(parent);
            }
            if (failure instanceof RuntimeException exception) throw exception;
            if (failure instanceof Error error) throw error;
        }
    }
}
