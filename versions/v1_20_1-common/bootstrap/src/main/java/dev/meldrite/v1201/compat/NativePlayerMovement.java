package dev.meldrite.v1201.compat;

import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

/** Per-connection Bukkit decisions after vanilla movement validation. */
public final class NativePlayerMovement {
    private Location lastEventLocation;
    private long teleportVersion;

    /** Teleports start a new movement origin and invalidate packets inside listeners. */
    public void reset() {
        lastEventLocation = null;
        teleportVersion++;
    }

    public boolean move(Player player, Location before, Location requested, Consumer<Location> correctPosition) {
        if (belowThreshold(before, requested.getX(), requested.getY(), requested.getZ(),
                requested.getYaw(), requested.getPitch())) return true;
        return dispatch(player, before, requested.clone(), correctPosition);
    }

    /** Packet coordinates need a Bukkit destination only once the accumulated move exceeds the threshold. */
    public boolean move(Player player, Location before, double x, double y, double z, float yaw, float pitch,
                        Consumer<Location> correctPosition) {
        if (belowThreshold(before, x, y, z, yaw, pitch)) return true;
        Location requested = before.clone();
        requested.setX(x);
        requested.setY(y);
        requested.setZ(z);
        requested.setYaw(yaw);
        requested.setPitch(pitch);
        return dispatch(player, before, requested, correctPosition);
    }

    private boolean belowThreshold(Location before, double x, double y, double z, float yaw, float pitch) {
        if (lastEventLocation == null || !Objects.equals(lastEventLocation.getWorld(), before.getWorld())) {
            lastEventLocation = before.clone();
        }
        double dx = lastEventLocation.getX() - x;
        double dy = lastEventLocation.getY() - y;
        double dz = lastEventLocation.getZ() - z;
        float angle = Math.abs(lastEventLocation.getYaw() - yaw) + Math.abs(lastEventLocation.getPitch() - pitch);
        return dx * dx + dy * dy + dz * dz <= 1.0 / 256.0 && angle <= 10.0f;
    }

    private boolean dispatch(Player player, Location before, Location requested, Consumer<Location> correctPosition) {
        Location from = lastEventLocation.clone();
        lastEventLocation = requested;
        long version = teleportVersion;
        var event = new PlayerMoveEvent(player, from, requested.clone());
        player.getServer().getPluginManager().callEvent(event);
        if (event.isCancelled() || event.getTo() == null) {
            // Correction must not fire PlayerTeleportEvent and be cancelled again.
            correctPosition.accept(event.getFrom());
            reset();
            return false;
        }
        if (!requested.equals(event.getTo())) {
            player.teleport(event.getTo(), PlayerTeleportEvent.TeleportCause.PLUGIN);
            return false;
        }
        return version == teleportVersion && before.equals(player.getLocation());
    }
}
