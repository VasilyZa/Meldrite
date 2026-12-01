package dev.meldrite.v1201.compat;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderCenterPacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderLerpSizePacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderSizePacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderWarningDelayPacket;
import net.minecraft.network.protocol.game.ClientboundSetBorderWarningDistancePacket;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorldBorder;

/** World broadcasts cannot replace an explicitly assigned player border. */
public final class NativePlayerBorder {
    private NativePlayerBorder() { }
    public static Packet<?> personalize(ServerPlayer player, Packet<?> packet) {
        if (!(packet instanceof ClientboundInitializeBorderPacket || packet instanceof ClientboundSetBorderCenterPacket
                || packet instanceof ClientboundSetBorderLerpSizePacket || packet instanceof ClientboundSetBorderWarningDelayPacket
                || packet instanceof ClientboundSetBorderWarningDistancePacket || packet instanceof ClientboundSetBorderSizePacket)) return packet;
        if (!(player instanceof PaperEntityAccess access) || !(access.meldrite$getCachedBukkitEntity() instanceof org.bukkit.entity.Player facade)) return packet;
        return facade.getWorldBorder() instanceof CraftWorldBorder custom
                ? new ClientboundInitializeBorderPacket(custom.getHandle()) : packet;
    }
}
