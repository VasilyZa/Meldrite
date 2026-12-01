package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativePlayerInteractionEvents;
import dev.meldrite.v1201.compat.NativePlayerMiningState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Clears real mining state and rejects stale completion packets after a denied START. */
@Mixin(ServerPlayerGameMode.class)
public abstract class PlayerMiningStateMixin implements NativePlayerMiningState {
    @Shadow @Final protected ServerPlayer player;
    @Shadow protected ServerLevel level;
    @Shadow private boolean isDestroyingBlock;
    @Shadow private boolean hasDelayedDestroy;
    @Shadow private BlockPos destroyPos;
    @Shadow private BlockPos delayedDestroyPos;
    @Shadow private int lastSentState;
    @Unique private BlockPos meldrite$deniedMiningPosition;

    @Override
    public boolean meldrite$rejectCancelledMiningFinish(BlockPos position,
            ServerboundPlayerActionPacket.Action action, Direction face) {
        if (action == ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK
                && position.equals(meldrite$deniedMiningPosition)) {
            level.destroyBlockProgress(player.getId(), position, -1);
            NativePlayerInteractionEvents.resync(player, position, face);
            return true;
        }
        if (action == ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK
                && meldrite$deniedMiningPosition != null) {
            // Vanilla still compares destroyPos after isDestroyingBlock was cleared.
            if (position.equals(meldrite$deniedMiningPosition) || position.equals(destroyPos)) {
                NativePlayerInteractionEvents.resync(player, position, face);
            }
            return true;
        }
        return false;
    }

    @Override
    public void meldrite$cancelMiningStart(BlockPos position, Direction face) {
        if (isDestroyingBlock) level.destroyBlockProgress(player.getId(), destroyPos, -1);
        if (hasDelayedDestroy && (!isDestroyingBlock || !delayedDestroyPos.equals(destroyPos))) {
            level.destroyBlockProgress(player.getId(), delayedDestroyPos, -1);
        }
        isDestroyingBlock = false;
        hasDelayedDestroy = false;
        lastSentState = -1;
        meldrite$deniedMiningPosition = position.immutable();
        NativePlayerInteractionEvents.resync(player, position, face);
    }

    @Inject(method = "handleBlockBreakAction", at = @At(value = "FIELD",
            target = "Lnet/minecraft/server/level/ServerPlayerGameMode;destroyPos:Lnet/minecraft/core/BlockPos;",
            opcode = org.objectweb.asm.Opcodes.PUTFIELD, shift = At.Shift.AFTER), require = 1)
    private void meldrite$allowNewMiningStart(BlockPos position, ServerboundPlayerActionPacket.Action action,
            Direction face, int worldHeight, int sequence, CallbackInfo callback) {
        meldrite$deniedMiningPosition = null;
    }
}
