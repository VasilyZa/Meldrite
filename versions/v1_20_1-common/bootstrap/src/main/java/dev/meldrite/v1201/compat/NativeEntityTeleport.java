package dev.meldrite.v1201.compat;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.entity.EntityAccess;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Bukkit teleport events and facade identity around the native transfer operation. */
public final class NativeEntityTeleport {
    private static final class Transfer {
        final CraftEntity facade;
        final Entity previous;
        final ServerLevel previousWorld;
        Entity replacement;
        Transfer(CraftEntity facade, Entity previous) {
            this.facade = facade; this.previous = previous;
            this.previousWorld = (ServerLevel) previous.level();
        }
    }
    private static final ThreadLocal<Transfer> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Removal> REMOVAL = new ThreadLocal<>();
    private static final ThreadLocal<WorldTransfer> WORLD_TRANSFER = new ThreadLocal<>();
    private NativeEntityTeleport() { }

    /** Keeps both worlds available through native callbacks, facade binding and cleanup. */
    public static WorldTransfer beginWorldTransfer(ServerLevel source, ServerLevel target) {
        NativeEntityExtensions.requireThread(source);
        NativeEntityExtensions.requireThread(target);
        return new WorldTransfer(source, target);
    }

    public static boolean worldTransferInProgress(ServerLevel world) {
        for (WorldTransfer scope = WORLD_TRANSFER.get(); scope != null; scope = scope.parent) {
            if (scope.source == world || scope.target == world) return true;
        }
        return false;
    }

    public static final class WorldTransfer implements AutoCloseable {
        private final WorldTransfer parent;
        private final ServerLevel source;
        private final ServerLevel target;

        private WorldTransfer(ServerLevel source, ServerLevel target) {
            this.parent = WORLD_TRANSFER.get();
            this.source = source;
            this.target = target;
            WORLD_TRANSFER.set(this);
        }

        @Override
        public void close() {
            if (parent == null) WORLD_TRANSFER.remove(); else WORLD_TRANSFER.set(parent);
        }
    }

    /** Native indexes must finish removing an entity before a Mod callback's error escapes. */
    public static Removal beginRemoval(Entity entity) {
        return new Removal(entity);
    }

    public static boolean removalInProgress(EntityAccess entity) {
        for (Removal scope = REMOVAL.get(); scope != null; scope = scope.parent) {
            if (scope.entity == entity) return true;
        }
        return false;
    }

    public static void removalCallback(EntityAccess entity, Runnable callback) {
        Removal scope = REMOVAL.get();
        while (scope != null && scope.entity != entity) scope = scope.parent;
        if (scope == null) {
            callback.run();
            return;
        }
        try {
            callback.run();
        } catch (RuntimeException | Error failure) {
            if (scope.failure == null) scope.failure = failure;
            else if (scope.failure != failure) scope.failure.addSuppressed(failure);
        }
    }

    public static final class Removal implements AutoCloseable {
        private final Removal parent;
        private final Entity entity;
        private Throwable failure;

        private Removal(Entity entity) {
            this.parent = REMOVAL.get();
            this.entity = entity;
            REMOVAL.set(this);
        }

        @Override
        public void close() {
            if (parent == null) REMOVAL.remove(); else REMOVAL.set(parent);
            if (failure instanceof RuntimeException exception) throw exception;
            if (failure instanceof Error error) throw error;
        }
    }

    /** Chunk loading may finish on a worker; transfer and future completion run on the server thread. */
    public static CompletableFuture<Boolean> teleportAsync(CraftEntity facade, Location requested, PlayerTeleportEvent.TeleportCause cause) {
        Objects.requireNonNull(cause, "cause");
        Location destination = Objects.requireNonNull(requested, "location").clone();
        destination.checkFinite();
        if (!(destination.getWorld() instanceof CraftWorld world)) throw new IllegalArgumentException("TELEPORT_REQUIRES_NATIVE_WORLD");
        MinecraftServer server = world.getHandle().getServer();
        if (server != facade.getHandle().getServer()) throw new IllegalArgumentException("TELEPORT_REQUIRES_SAME_SERVER");
        var result = new CompletableFuture<Boolean>();
        try {
            world.getChunkAtAsyncUrgently(destination).whenComplete((chunk, failure) -> finishAsync(server, result, () -> {
                if (failure != null) result.completeExceptionally(failure);
                else result.complete(chunk != null && teleport(facade, destination, cause));
            }));
        } catch (Throwable failure) {
            finishAsync(server, result, () -> result.completeExceptionally(failure));
        }
        return result;
    }

    private static void finishAsync(MinecraftServer server, CompletableFuture<Boolean> result, Runnable completion) {
        try {
            server.execute(() -> {
                if (result.isDone()) return;
                try { completion.run(); }
                catch (Throwable failure) { result.completeExceptionally(failure); }
            });
        } catch (Throwable failure) { result.completeExceptionally(failure); }
    }

    public static boolean teleport(CraftEntity facade, Location requested, PlayerTeleportEvent.TeleportCause cause) {
        Objects.requireNonNull(cause, "cause");
        Location destination = Objects.requireNonNull(requested, "location").clone();
        ServerLevel target = world(destination);
        Entity entity = facade.getHandle();
        NativeEntityExtensions.requireThread(entity);
        if (target.getServer() != entity.getServer()) throw new IllegalArgumentException("TELEPORT_REQUIRES_SAME_SERVER");
        if (!canEnter(target)) return false;
        if (entity.isRemoved() || !entity.isAlive() || entity.isVehicle()) return false;
        Location from = facade.getLocation();
        if (facade instanceof CraftPlayer player) {
            var event = new PlayerTeleportEvent(player, from, destination, cause);
            facade.getServer().getPluginManager().callEvent(event);
            if (event.isCancelled() || event.getTo() == null) return false;
            destination = event.getTo().clone();
        } else {
            var event = new EntityTeleportEvent(facade, from, destination);
            facade.getServer().getPluginManager().callEvent(event);
            if (event.isCancelled() || event.getTo() == null) return false;
            destination = event.getTo().clone();
        }
        target = world(destination);
        if (target.getServer() != entity.getServer()) throw new IllegalArgumentException("TELEPORT_REQUIRES_SAME_SERVER");
        if (!canEnter(target)) return false;
        if (entity.isRemoved() || facade.getHandle() != entity || entity.isVehicle()) return false;
        if (facade instanceof CraftPlayer player && ((ServerPlayer) entity).containerMenu != ((ServerPlayer) entity).inventoryMenu)
            player.closeInventory(org.bukkit.event.inventory.InventoryCloseEvent.Reason.TELEPORT);
        if (!canEnter(target) || entity.isRemoved() || facade.getHandle() != entity) return false;
        var previous = CURRENT.get();
        var transfer = new Transfer(facade, entity);
        CURRENT.set(transfer);
        try (var scope = beginWorldTransfer(transfer.previousWorld, target)) {
            entity.stopRiding();
            if (entity.isPassenger() || !canEnter(target)) return false;
            boolean success = entity.teleportTo(target, destination.getX(), destination.getY(), destination.getZ(),
                    Set.of(), destination.getYaw(), destination.getPitch());
            if (!success) return false;
            if (entity instanceof ServerPlayer player && player.serverLevel() != transfer.previousWorld) {
                if (transfer.replacement == null) playerWorldChanged(player);
                ((CraftPlayer) facade).meldrite$restoreClientState();
                facade.getServer().getPluginManager().callEvent(new PlayerChangedWorldEvent((CraftPlayer) facade,
                        NativeEntityExtensions.world(transfer.previousWorld)));
            } else if (!(entity instanceof ServerPlayer) && target != transfer.previousWorld && transfer.replacement == null) {
                if (entity.level() == target && !entity.isRemoved()) entityWorldChanged(entity);
                else throw new IllegalStateException("NATIVE_TELEPORT_REBIND_MISSING");
            }
            return true;
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    /** Called before a cloned entity enters the destination world's tracker. */
    public static void beforeDimensionInsert(Entity replacement) {
        Transfer transfer = CURRENT.get();
        if (transfer == null || transfer.previous instanceof ServerPlayer || !replacement.getUUID().equals(transfer.previous.getUUID())) return;
        if (transfer.replacement != null) throw new IllegalStateException("NATIVE_TELEPORT_REBOUND_TWICE");
        NativeEntityExtensions.rebind(transfer.facade, transfer.previous, replacement);
        transfer.replacement = replacement;
    }

    /** Native portals and teleports also clone entities without a Bukkit teleport in progress. */
    public static void beforeDimensionInsert(Entity previous, Entity replacement) {
        Transfer transfer = CURRENT.get();
        if (transfer != null && transfer.previous == previous) {
            beforeDimensionInsert(replacement);
            return;
        }
        if (previous instanceof ServerPlayer || !(previous instanceof PaperEntityAccess access)) return;
        CraftEntity facade = access.meldrite$getCachedBukkitEntity();
        if (facade != null) NativeEntityExtensions.rebind(facade, previous, replacement);
    }

    /** Restores a tentative binding when the destination rejects the cloned entity. */
    public static void dimensionInsertRejected(Entity previous, Entity replacement) {
        if (previous == replacement) return;
        CraftEntity facade = NativeEntityExtensions.state(replacement).meldrite$getCachedBukkitEntity();
        if (facade != null) {
            if (previous.isRemoved()) {
                throw new IllegalStateException("NATIVE_TELEPORT_ROLLBACK_SOURCE_REMOVED");
            }
            NativeEntityExtensions.rebind(facade, replacement, previous);
        }
        Transfer transfer = CURRENT.get();
        if (transfer != null && transfer.previous == previous && transfer.replacement == replacement) {
            transfer.replacement = null;
        }
    }

    /** Forge teleporters may move the original object instead of cloning it. */
    public static void nativeEntityWorldChanged(Entity entity) {
        if (entity instanceof ServerPlayer || !(entity.level() instanceof ServerLevel) || entity.isRemoved()) return;
        Transfer transfer = CURRENT.get();
        if (transfer != null && transfer.previous == entity) {
            // The source cache can retain a facade tentatively bound to its clone.
            if (!NativeEntityExtensions.isCachedFor(transfer.facade, entity)) return;
            transfer.facade.meldrite$rebindNative(entity);
            transfer.replacement = entity.level() == transfer.previousWorld ? null : entity;
            return;
        }
        CraftEntity facade = NativeEntityExtensions.state(entity).meldrite$getCachedBukkitEntity();
        if (facade != null && NativeEntityExtensions.isCachedFor(facade, entity)) facade.meldrite$rebindNative(entity);
    }

    /** A player transfer retains the same native object but changes its world identity. */
    public static void playerWorldChanged(ServerPlayer player) {
        Transfer transfer = CURRENT.get();
        if (transfer != null && transfer.previous == player) {
            if (player.serverLevel() == transfer.previousWorld) return;
            transfer.facade.meldrite$rebindNative(player);
            transfer.replacement = player;
            return;
        }
        // Initial world assignment has no facade. A respawn cache may still refer
        // to the previous native player until replacement publication completes.
        CraftEntity cached = NativeEntityExtensions.state(player).meldrite$getCachedBukkitEntity();
        if (cached instanceof CraftPlayer facade && facade.getHandle() == player) {
            facade.meldrite$rebindNative(player);
        }
    }
    public static void entityWorldChanged(Entity entity) {
        Transfer transfer = CURRENT.get();
        if (transfer == null || transfer.previous != entity || entity instanceof ServerPlayer || entity.level() == transfer.previousWorld) return;
        transfer.facade.meldrite$rebindNative(entity);
        transfer.replacement = entity;
    }

    public static boolean canEnter(ServerLevel world) {
        WorldLifecycleAccess lifecycle = (WorldLifecycleAccess) world;
        return !lifecycle.meldrite$worldClosed() && !lifecycle.meldrite$worldUnloading()
                && world.getServer().getLevel(world.dimension()) == world;
    }

    private static ServerLevel world(Location location) {
        location.checkFinite();
        if (!(location.getWorld() instanceof CraftWorld world)) throw new IllegalArgumentException("TELEPORT_REQUIRES_NATIVE_WORLD");
        NativeEntityExtensions.requireThread(world.getHandle());
        return world.getHandle();
    }
}
