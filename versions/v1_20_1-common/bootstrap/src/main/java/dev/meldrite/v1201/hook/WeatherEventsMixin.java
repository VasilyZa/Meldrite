package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeWeatherEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.ServerLevelData;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Preserves each native weather caller's transition cause and cancellation boundary. */
@Mixin(ServerLevel.class)
public abstract class WeatherEventsMixin {
    @WrapOperation(method = "advanceWeatherCycle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/ServerLevelData;setRaining(Z)V"), require = 1)
    private void meldrite$naturalRain(ServerLevelData data, boolean raining, Operation<Void> original) {
        if (NativeWeatherEvents.allowRainChange((ServerLevel) (Object) this, raining, WeatherChangeEvent.Cause.NATURAL)) {
            original.call(data, raining);
        }
    }

    @WrapOperation(method = "advanceWeatherCycle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/ServerLevelData;setThundering(Z)V"), require = 1)
    private void meldrite$naturalThunder(ServerLevelData data, boolean thundering, Operation<Void> original) {
        if (NativeWeatherEvents.allowThunderChange((ServerLevel) (Object) this, thundering, ThunderChangeEvent.Cause.NATURAL)) {
            original.call(data, thundering);
        }
    }

    @WrapOperation(method = "setWeatherParameters", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/ServerLevelData;setRaining(Z)V"), require = 1)
    private void meldrite$commandRain(ServerLevelData data, boolean raining, Operation<Void> original) {
        if (NativeWeatherEvents.allowRainChange((ServerLevel) (Object) this, raining, WeatherChangeEvent.Cause.COMMAND)) {
            original.call(data, raining);
        }
    }

    @WrapOperation(method = "setWeatherParameters", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/ServerLevelData;setThundering(Z)V"), require = 1)
    private void meldrite$commandThunder(ServerLevelData data, boolean thundering, Operation<Void> original) {
        if (NativeWeatherEvents.allowThunderChange((ServerLevel) (Object) this, thundering, ThunderChangeEvent.Cause.COMMAND)) {
            original.call(data, thundering);
        }
    }

    @WrapOperation(method = "resetWeatherCycle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/ServerLevelData;setRaining(Z)V"), require = 1)
    private void meldrite$sleepRain(ServerLevelData data, boolean raining, Operation<Void> original) {
        if (NativeWeatherEvents.allowRainChange((ServerLevel) (Object) this, raining, WeatherChangeEvent.Cause.SLEEP)) {
            original.call(data, raining);
        }
    }

    @WrapOperation(method = "resetWeatherCycle", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/storage/ServerLevelData;setThundering(Z)V"), require = 1)
    private void meldrite$sleepThunder(ServerLevelData data, boolean thundering, Operation<Void> original) {
        if (NativeWeatherEvents.allowThunderChange((ServerLevel) (Object) this, thundering, ThunderChangeEvent.Cause.SLEEP)) {
            original.call(data, thundering);
        }
    }
}
