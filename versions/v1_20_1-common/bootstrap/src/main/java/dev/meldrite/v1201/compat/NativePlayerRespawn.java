package dev.meldrite.v1201.compat;

import dev.meldrite.v1201.hook.PlayerManagerDataAccess;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/** Bukkit state and events around the vanilla player replacement lifecycle. */
public final class NativePlayerRespawn {
    private record Request(Location location, PlayerRespawnEvent.RespawnReason reason) { }
    private static final class Lifecycle {
        final ServerPlayer previous;
        final CraftPlayer facade;
        final ServerLevel previousWorld;
        final boolean alive;
        final Request request;
        final Lifecycle outer;
        ServerPlayer replacement;
        boolean cancelled;
        Lifecycle(ServerPlayer previous, boolean alive, Request request, Lifecycle outer) {
            this.previous = previous; this.alive = alive; this.request = request;
            this.outer = outer;
            this.previousWorld = previous.serverLevel();
            this.facade = (CraftPlayer) NativeEntityExtensions.bukkit(previous);
        }
    }
    private static final ThreadLocal<Request> REQUEST = new ThreadLocal<>();
    private static final ThreadLocal<Lifecycle> CURRENT = new ThreadLocal<>();
    private NativePlayerRespawn() { }

    public static void respawn(CraftPlayer player) {
        var nativePlayer = player.getHandle();
        NativeEntityExtensions.requireThread(nativePlayer);
        if (nativePlayer.getHealth() > 0 || nativePlayer.connection == null || !nativePlayer.connection.isAcceptingMessages()
                || nativePlayer.server.getPlayerList().getPlayer(nativePlayer.getUUID()) != nativePlayer) return;
        requested(null, PlayerRespawnEvent.RespawnReason.PLUGIN,
                () -> nativePlayer.server.getPlayerList().respawn(nativePlayer, false));
    }

    public static <T> T requested(Location location, PlayerRespawnEvent.RespawnReason reason, Supplier<T> action) {
        if (location != null) validate(location);
        Request previous = REQUEST.get();
        REQUEST.set(new Request(location == null ? null : location.clone(), Objects.requireNonNull(reason, "reason")));
        try { return action.get(); }
        finally { if (previous == null) REQUEST.remove(); else REQUEST.set(previous); }
    }

    /** Called for every native respawn, including normal client death and End return. */
    public static ServerPlayer lifecycle(ServerPlayer previous, boolean alive, Supplier<ServerPlayer> action) {
        if (!NativeEntityExtensions.eventsAvailable()) return action.get();
        NativeEntityExtensions.requireThread(previous);
        NativePlayerDeathEvents.checkRespawn(previous);
        Lifecycle outer = CURRENT.get();
        for (Lifecycle pending = outer; pending != null; pending = pending.outer) {
            if (pending.previous.server == previous.server && pending.previous.getUUID().equals(previous.getUUID())) {
                throw new IllegalStateException("PLAYER_RESPAWN_REENTRY");
            }
        }
        Lifecycle current = new Lifecycle(previous, alive, REQUEST.get(), outer);
        CURRENT.set(current);
        try {
            ServerPlayer result = action.get();
            if (current.replacement != result) throw new IllegalStateException("NATIVE_RESPAWN_PREPARATION_MISSING");
            NativePlayerDeathEvents.respawned(previous, alive);
            if (current.cancelled) return result;
            current.facade.meldrite$restoreClientState();
            if (result.serverLevel() != current.previousWorld) {
                current.facade.getServer().getPluginManager().callEvent(new PlayerChangedWorldEvent(current.facade,
                        NativeEntityExtensions.world(current.previousWorld)));
            }
            return result;
        } finally { if (outer == null) CURRENT.remove(); else CURRENT.set(outer); }
    }

    /** Runs after vanilla copy/position selection, before packets and world insertion. */
    public static ServerLevel prepare(ServerPlayer replacement, ServerLevel destinationWorld,
            ServerLevel spawnWorld, Optional<Vec3> respawnPosition) {
        Lifecycle current = CURRENT.get();
        if (current == null) return destinationWorld;
        if (current.replacement != null) throw new IllegalStateException("NATIVE_RESPAWN_PREPARED_TWICE");
        if (!current.previous.getUUID().equals(replacement.getUUID())) throw new IllegalStateException("NATIVE_RESPAWN_IDENTITY_CHANGED");
        NativeEntityExtensions.rebind(current.facade, current.previous, replacement);
        replacement.connection.player = replacement;
        // Vanilla normally updates the UUID index after inserting the replacement. A disconnect
        // in the event below skips that insertion and remove() only accepts the indexed instance.
        var index = ((PlayerManagerDataAccess) replacement.server.getPlayerList()).meldrite$playersByUuid();
        if (index.get(replacement.getUUID()) == current.previous) {
            index.put(replacement.getUUID(), replacement);
        }
        Location location = current.request != null && current.request.location() != null
                ? current.request.location().clone() : current.facade.getLocation();
        var spawnPoint = current.previous.getRespawnPosition();
        var block = spawnWorld != null && spawnPoint != null && respawnPosition.isPresent() ? spawnWorld.getBlockState(spawnPoint) : null;
        boolean bed = block != null && block.getBlock() instanceof BedBlock;
        boolean anchor = block != null && block.is(Blocks.RESPAWN_ANCHOR);
        var reason = current.request == null ? (current.alive ? PlayerRespawnEvent.RespawnReason.END_PORTAL : PlayerRespawnEvent.RespawnReason.DEATH)
                : current.request.reason();
        var event = new PlayerRespawnEvent(current.facade, location, bed, anchor, reason);
        current.facade.getServer().getPluginManager().callEvent(event);
        if (current.facade.getHandle() != replacement || replacement.connection == null
                || replacement.connection.player != replacement
                || !current.previous.getUUID().equals(replacement.getUUID())) {
            throw new IllegalStateException("PLAYER_RESPAWN_CALLBACK_STATE_CHANGED");
        }
        if (replacement.isRemoved() || !replacement.connection.isAcceptingMessages()) {
            current.replacement = replacement;
            current.cancelled = true;
            return destinationWorld;
        }
        location = event.getRespawnLocation();
        ServerLevel selected = validate(location);
        if (selected.getServer() != replacement.server) throw new IllegalArgumentException("RESPAWN_REQUIRES_SAME_SERVER");
        if (selected != replacement.serverLevel()) {
            replacement.setServerLevel(selected);
            replacement.gameMode.setLevel(selected);
            // The event may change dimensions after the first native replacement publication.
            current.facade.meldrite$rebindNative(replacement);
        }
        replacement.moveTo(location.getX(), location.getY(), location.getZ(), location.getYaw(), location.getPitch());
        // Event destinations need the same native suffocation escape as the initial spawn.
        while (!selected.noCollision(replacement) && replacement.getY() < selected.getMaxBuildHeight()) {
            replacement.setPos(replacement.getX(), replacement.getY() + 1, replacement.getZ());
        }
        current.replacement = replacement;
        return selected;
    }

    public static boolean cancelled() {
        Lifecycle current = CURRENT.get();
        return current != null && current.cancelled;
    }

    private static ServerLevel validate(Location location) {
        Objects.requireNonNull(location, "location").checkFinite();
        if (!(location.getWorld() instanceof CraftWorld world)) throw new IllegalArgumentException("RESPAWN_REQUIRES_NATIVE_WORLD");
        ServerLevel nativeWorld = world.getHandle();
        NativeEntityExtensions.requireThread(nativeWorld);
        return nativeWorld;
    }
}
