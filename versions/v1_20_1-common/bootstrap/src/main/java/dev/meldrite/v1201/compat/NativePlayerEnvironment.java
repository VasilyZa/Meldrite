package dev.meldrite.v1201.compat;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;

/** Rewrites native world broadcasts using the player's effective environment. */
public final class NativePlayerEnvironment {
    private NativePlayerEnvironment() {}
    public static Packet<?> personalize(Packet<?> packet, NativePlayerState state, long worldTime, boolean daylightCycle) {
        if (packet instanceof net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket && state.viewDistance >= 0) return new net.minecraft.network.protocol.game.ClientboundSetChunkCacheRadiusPacket(state.viewDistance);
        if (packet instanceof net.minecraft.network.protocol.game.ClientboundSetSimulationDistancePacket && state.simulationDistance >= 0) return new net.minecraft.network.protocol.game.ClientboundSetSimulationDistancePacket(state.simulationDistance);
        if (packet instanceof ClientboundSetTimePacket time && (state.timeOffset != 0 || !state.relativeTime)) {
            return new ClientboundSetTimePacket(time.getGameTime(), state.playerTime(worldTime), state.relativeTime && daylightCycle);
        }
        if (state.weather != null && packet instanceof ClientboundGameEventPacket game) {
            boolean rain = state.weather == org.bukkit.WeatherType.DOWNFALL; var reason = game.getEvent();
            if (reason == ClientboundGameEventPacket.START_RAINING || reason == ClientboundGameEventPacket.STOP_RAINING)
                return new ClientboundGameEventPacket(rain ? ClientboundGameEventPacket.START_RAINING : ClientboundGameEventPacket.STOP_RAINING, 0);
            if (reason == ClientboundGameEventPacket.RAIN_LEVEL_CHANGE) return new ClientboundGameEventPacket(reason, rain ? 1 : 0);
            if (reason == ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE) return new ClientboundGameEventPacket(reason, 0);
        }
        return packet;
    }
}
