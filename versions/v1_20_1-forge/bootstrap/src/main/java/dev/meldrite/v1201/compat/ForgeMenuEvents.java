package dev.meldrite.v1201.compat;

import java.util.function.Consumer;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.bukkit.event.inventory.InventoryCloseEvent;

/** Coordinates the shared menu gate with Forge's close-before-create protocol. */
public final class ForgeMenuEvents {
    private ForgeMenuEvents() { }

    public static void openScreen(ServerPlayer player, MenuProvider provider, Consumer<MenuProvider> nativeOpen) {
        AbstractContainerMenu previous = player.containerMenu;
        InventoryEventBridge.pushCloseReason(InventoryCloseEvent.Reason.OPEN_NEW);
        try {
            MenuProvider guarded = InventoryEventBridge.wrapOpenFactory(player, provider, view -> {
                var event = InventoryEventBridge.callOpenEvent(view);
                if (event.isCancelled() && previous != player.inventoryMenu
                        && player.containerMenu == player.inventoryMenu) {
                    player.connection.send(new ClientboundContainerClosePacket(previous.containerId));
                }
                return event;
            });
            nativeOpen.accept(guarded);
        } finally {
            InventoryEventBridge.popCloseReason();
        }
    }
}
