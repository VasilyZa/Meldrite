package dev.meldrite.v1201.compat;

import net.minecraft.server.level.ServerLevel;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;

/** Coordinates cancellable weather transitions before native state and packets change. */
public final class NativeWeatherEvents {
    private NativeWeatherEvents() { }

    public static boolean allowRainChange(ServerLevel world, boolean raining, WeatherChangeEvent.Cause cause) {
        if (world.getLevelData().isRaining() == raining || !NativeEntityExtensions.eventsAvailable()) return true;
        var bukkit = NativeEntityExtensions.world(world);
        var event = new WeatherChangeEvent(bukkit, raining, cause);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }

    public static boolean allowThunderChange(ServerLevel world, boolean thundering, ThunderChangeEvent.Cause cause) {
        if (world.getLevelData().isThundering() == thundering || !NativeEntityExtensions.eventsAvailable()) return true;
        var bukkit = NativeEntityExtensions.world(world);
        var event = new ThunderChangeEvent(bukkit, thundering, cause);
        org.bukkit.Bukkit.getPluginManager().callEvent(event);
        return !event.isCancelled();
    }
}
