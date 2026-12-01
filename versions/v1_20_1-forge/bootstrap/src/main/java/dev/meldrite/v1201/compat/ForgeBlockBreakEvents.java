package dev.meldrite.v1201.compat;

import dev.meldrite.v1201.bridge.HookGateway;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.level.BlockEvent;

/** Coordinates the completed Forge event with the shared Bukkit action ingress. */
public final class ForgeBlockBreakEvents {
    private ForgeBlockBreakEvents() { }

    public static boolean afterForge(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return event.isCanceled();
        var context = NativeBlockBreakContext.current(player, event.getPos());
        if (context == null) return event.isCanceled();

        boolean forgeCancelled = event.isCanceled();
        var decision = HookGateway.current().before(player, event.getPos(),
                Math.max(0, event.getExpToDrop()), forgeCancelled);
        event.setCanceled(forgeCancelled || decision.cancelled());
        decision.blockBreak().ifPresent(changes -> {
            event.setExpToDrop(changes.experience());
            context.dropItems(changes.dropItems());
        });
        if (!event.isCanceled()) context.approved();
        return event.isCanceled();
    }
}
