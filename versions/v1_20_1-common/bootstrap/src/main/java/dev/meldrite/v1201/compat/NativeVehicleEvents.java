package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.world.entity.Entity;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Vehicle;
import org.bukkit.event.vehicle.VehicleMoveEvent;
import org.bukkit.event.vehicle.VehicleUpdateEvent;

public final class NativeVehicleEvents {
    private static final ThreadLocal<Set<Entity>> TICKING = new ThreadLocal<>();

    private NativeVehicleEvents() { }

    public static void tick(Entity entity, Operation<Void> original) {
        if (!available(entity) || VehicleMoveEvent.getHandlerList().getRegisteredListeners().length == 0
                && VehicleUpdateEvent.getHandlerList().getRegisteredListeners().length == 0) {
            original.call();
            return;
        }
        NativeEntityExtensions.requireThread(entity);
        Set<Entity> active = TICKING.get();
        if (active == null) {
            active = Collections.newSetFromMap(new IdentityHashMap<>());
            TICKING.set(active);
        }
        if (!active.add(entity)) {
            original.call();
            return;
        }
        try {
            var world = entity.level();
            Vehicle vehicle = (Vehicle) NativeEntityExtensions.bukkit(entity);
            Location from = vehicle.getLocation();
            original.call();
            if (!available(entity) || entity.level() != world) return;
            Location to = vehicle.getLocation();
            Bukkit.getPluginManager().callEvent(new VehicleUpdateEvent(vehicle));
            if (available(entity) && vehicle.getLocation().equals(to) && !from.equals(to)) {
                Bukkit.getPluginManager().callEvent(new VehicleMoveEvent(vehicle, from, to));
            }
        } finally {
            active.remove(entity);
            if (active.isEmpty()) TICKING.remove();
        }
    }

    private static boolean available(Entity entity) {
        return !entity.level().isClientSide && !entity.isRemoved() && NativeEntityExtensions.eventsAvailable()
                && NativeEntityExtensions.state(entity).meldrite$isTracked();
    }
}
