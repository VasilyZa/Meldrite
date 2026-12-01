package dev.meldrite.v1201.compat;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.network.protocol.game.ServerboundPlayerCommandPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Strider;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityToggleSwimEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.event.entity.StriderTemperatureChangeEvent;

/** Cancellable Bukkit decisions before native entity flags and client actions commit. */
public final class NativeEntityToggleEvents {
    private static final ThreadLocal<Set<Strider>> TEMPERATURE = new ThreadLocal<>();

    private NativeEntityToggleEvents() { }

    public static boolean swimming(Entity entity, boolean swimming) {
        if (!(entity instanceof LivingEntity) || entity.isSwimming() == swimming
                || !NativeEntityExtensions.eventsAvailable()
                || !NativeEntityExtensions.state(entity).meldrite$isTracked()) return true;
        NativeEntityExtensions.requireThread(entity);
        var facade = (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(entity);
        var event = new EntityToggleSwimEvent(facade, swimming);
        facade.getServer().getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    public static boolean clientCommand(ServerPlayer player, ServerboundPlayerCommandPacket.Action mode) {
        if (player.isRemoved()) return false;
        if (!NativeEntityExtensions.eventsAvailable()) return true;
        boolean sneaking = mode == ServerboundPlayerCommandPacket.Action.PRESS_SHIFT_KEY
                || mode == ServerboundPlayerCommandPacket.Action.RELEASE_SHIFT_KEY;
        boolean sprinting = mode == ServerboundPlayerCommandPacket.Action.START_SPRINTING
                || mode == ServerboundPlayerCommandPacket.Action.STOP_SPRINTING;
        if (!sneaking && !sprinting) return true;
        NativeEntityExtensions.requireThread(player);
        var facade = (Player) NativeEntityExtensions.bukkit(player);
        Event event = sneaking
                ? new PlayerToggleSneakEvent(facade, mode == ServerboundPlayerCommandPacket.Action.PRESS_SHIFT_KEY)
                : new PlayerToggleSprintEvent(facade, mode == ServerboundPlayerCommandPacket.Action.START_SPRINTING);
        facade.getServer().getPluginManager().callEvent(event);
        return !((Cancellable) event).isCancelled() && !player.isRemoved();
    }

    public static boolean gliding(Entity entity, boolean gliding) {
        if (!(entity instanceof LivingEntity living) || entity.level().isClientSide || living.isFallFlying() == gliding
                || !NativeEntityExtensions.eventsAvailable()
                || EntityToggleGlideEvent.getHandlerList().getRegisteredListeners().length == 0
                || !NativeEntityExtensions.state(entity).meldrite$isTracked()) return true;
        NativeEntityExtensions.requireThread(entity);
        var event = new EntityToggleGlideEvent((org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(living), gliding);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled() && !entity.isRemoved();
    }

    public static boolean striderTemperature(Strider strider, boolean shivering) {
        if (strider.level().isClientSide || strider.isSuffocating() == shivering
                || !NativeEntityExtensions.eventsAvailable()
                || StriderTemperatureChangeEvent.getHandlerList().getRegisteredListeners().length == 0
                || !NativeEntityExtensions.state(strider).meldrite$isTracked()) return true;
        NativeEntityExtensions.requireThread(strider);
        if (strider.isRemoved()) return false;
        var world = strider.level();
        var position = strider.position();
        var vehicle = strider.getVehicle();
        boolean before = strider.isSuffocating();
        Set<Strider> active = TEMPERATURE.get();
        if (active == null) {
            active = Collections.newSetFromMap(new IdentityHashMap<>());
            TEMPERATURE.set(active);
        }
        if (!active.add(strider)) return false;
        try {
            var event = new StriderTemperatureChangeEvent(
                    (org.bukkit.entity.Strider) NativeEntityExtensions.bukkit(strider), shivering);
            org.bukkit.Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled() && !strider.isRemoved() && strider.level() == world
                    && strider.position().equals(position) && strider.getVehicle() == vehicle
                    && strider.isSuffocating() == before;
        } finally {
            active.remove(strider);
            if (active.isEmpty()) TEMPERATURE.remove();
        }
    }
}
