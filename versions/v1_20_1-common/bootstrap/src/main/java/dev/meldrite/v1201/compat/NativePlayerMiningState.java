package dev.meldrite.v1201.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;

/** Shares native mining cancellation between the platform-specific event entry points. */
public interface NativePlayerMiningState {
    boolean meldrite$rejectCancelledMiningFinish(BlockPos position,
            ServerboundPlayerActionPacket.Action action, Direction face);

    void meldrite$cancelMiningStart(BlockPos position, Direction face);
}
