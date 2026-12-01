package dev.meldrite.v1201.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.LeftClickBlock;
import net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock;
import net.minecraftforge.eventbus.api.Event.Result;
import org.bukkit.event.Event;

/** Merges Bukkit decisions after Forge has finished dispatching the native interaction. */
public final class ForgePlayerInteractionEvents {
    private ForgePlayerInteractionEvents() { }

    public static LeftClickBlock leftClick(ServerPlayer player, NativePlayerMiningState mining,
            ServerboundPlayerActionPacket.Action action, LeftClickBlock nativeEvent) {
        if (action != ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK) {
            if (mining.meldrite$rejectCancelledMiningFinish(nativeEvent.getPos(), action, nativeEvent.getFace())) {
                nativeEvent.setCanceled(true);
            }
            return nativeEvent;
        }

        boolean cancelled = nativeEvent.isCanceled()
                || (!player.isCreative() && nativeEvent.getResult() == Result.DENY);
        // Forge 47.4.29's server mining path does not consume getUseItem().
        // Preserve that native behavior while applying Bukkit's item decision independently.
        var event = NativePlayerInteractionEvents.block(player, nativeEvent.getHand(), nativeEvent.getPos(),
                nativeEvent.getFace(), null, false,
                cancelled ? Event.Result.DENY : bukkit(nativeEvent.getUseBlock()),
                cancelled ? Event.Result.DENY : Event.Result.DEFAULT);
        if (event != null) {
            nativeEvent.setUseBlock(merge(nativeEvent.getUseBlock(), event.useInteractedBlock()));
        }
        if (cancelled || (event != null && event.useItemInHand() == Event.Result.DENY)) {
            nativeEvent.setCanceled(true);
            mining.meldrite$cancelMiningStart(nativeEvent.getPos(), nativeEvent.getFace());
        }
        return nativeEvent;
    }

    public static RightClickBlock rightClick(ServerPlayer player, RightClickBlock nativeEvent) {
        boolean cancelled = nativeEvent.isCanceled();
        Result useBlock = nativeEvent.getUseBlock();
        Result useItem = nativeEvent.getUseItem();
        var event = NativePlayerInteractionEvents.block(player, nativeEvent.getHand(), nativeEvent.getPos(),
                nativeEvent.getFace(), nativeEvent.getHitVec().getLocation(), true,
                cancelled ? Event.Result.DENY : bukkit(useBlock),
                cancelled ? Event.Result.DENY : bukkit(useItem));
        if (event == null) return nativeEvent;

        // Each event bus retains its veto, including when a later Bukkit listener allows use.
        Result mergedBlock = merge(useBlock, event.useInteractedBlock());
        Result mergedItem = merge(useItem, event.useItemInHand());
        // Forge's spectator branch opens the menu before consulting useBlock.
        boolean denied = mergedBlock == Result.DENY && mergedItem == Result.DENY;
        boolean deniedSpectatorMenu = player.isSpectator() && mergedBlock == Result.DENY;
        if (!cancelled && (denied || deniedSpectatorMenu)) {
            nativeEvent.setCanceled(true);
            nativeEvent.setCancellationResult(denied ? InteractionResult.FAIL : InteractionResult.PASS);
        }
        nativeEvent.setUseBlock(mergedBlock);
        nativeEvent.setUseItem(mergedItem);
        if (cancelled || mergedBlock == Result.DENY || mergedItem == Result.DENY) {
            NativePlayerInteractionEvents.resync(player, nativeEvent.getPos(), nativeEvent.getFace());
        }
        return nativeEvent;
    }

    private static Event.Result bukkit(Result result) {
        return switch (result) {
            case DEFAULT -> Event.Result.DEFAULT;
            case ALLOW -> Event.Result.ALLOW;
            case DENY -> Event.Result.DENY;
        };
    }

    private static Result merge(Result nativeResult, Event.Result result) {
        if (nativeResult == Result.DENY || result == Event.Result.DENY) return Result.DENY;
        return switch (result) {
            case ALLOW -> Result.ALLOW;
            case DEFAULT -> nativeResult;
            case DENY -> Result.DENY;
        };
    }
}
