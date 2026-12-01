package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.ActionDecision;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;

/** Applies the cancellation side of a pre-commit block transaction atomically. */
public final class BlockBreakBridge {
    private BlockBreakBridge() {}

    public static boolean apply(ServerPlayer player, BlockPos position, ActionDecision decision) {
        if (!decision.cancelled()) return false;
        player.connection.send(new ClientboundBlockUpdatePacket(position, player.serverLevel().getBlockState(position)));
        return true;
    }
}
