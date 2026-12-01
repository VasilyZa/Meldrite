package dev.meldrite.v1201.compat;

import com.destroystokyo.paper.ClientOption;
import com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent;
import java.util.Map;
import java.util.function.BooleanSupplier;
import net.minecraft.network.protocol.game.ServerboundClientInformationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.HumanoidArm;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerChangedMainHandEvent;
import org.bukkit.event.player.PlayerLocaleChangeEvent;
import org.bukkit.inventory.MainHand;

/** Publishes the incoming options while the facade still exposes the previous client state. */
public final class NativeClientOptionsEvents {
    private NativeClientOptionsEvents() { }

    public static void dispatch(ServerPlayer player, ServerboundClientInformationPacket packet, BooleanSupplier current) {
        if (!NativeEntityExtensions.eventsAvailable()) return;
        boolean options = PlayerClientOptionsChangeEvent.getHandlerList().getRegisteredListeners().length != 0;
        boolean locale = PlayerLocaleChangeEvent.getHandlerList().getRegisteredListeners().length != 0;
        boolean hand = PlayerChangedMainHandEvent.getHandlerList().getRegisteredListeners().length != 0;
        if (!options && !locale && !hand) return;
        NativeEntityExtensions.requireThread(player);
        var facade = (Player) NativeEntityExtensions.bukkit(player);
        var mainHand = packet.mainHand() == HumanoidArm.LEFT ? MainHand.LEFT : MainHand.RIGHT;
        if (options) {
            Map<ClientOption<?>, ?> values = Map.of(
                    ClientOption.LOCALE, packet.language(),
                    ClientOption.VIEW_DISTANCE, packet.viewDistance(),
                    ClientOption.CHAT_VISIBILITY, ClientOption.ChatVisibility.valueOf(packet.chatVisibility().name()),
                    ClientOption.CHAT_COLORS_ENABLED, packet.chatColors(),
                    ClientOption.SKIN_PARTS, new NativeSkinParts(packet.modelCustomisation()),
                    ClientOption.MAIN_HAND, mainHand,
                    ClientOption.ALLOW_SERVER_LISTINGS, packet.allowsListing(),
                    ClientOption.TEXT_FILTERING_ENABLED, packet.textFilteringEnabled());
            Bukkit.getPluginManager().callEvent(new PlayerClientOptionsChangeEvent(facade, values));
        }
        if (!current.getAsBoolean()) return;
        if (locale && !facade.getLocale().equals(packet.language())) {
            Bukkit.getPluginManager().callEvent(new PlayerLocaleChangeEvent(facade, packet.language()));
        }
        if (!current.getAsBoolean()) return;
        if (hand && facade.getMainHand() != mainHand) {
            Bukkit.getPluginManager().callEvent(new PlayerChangedMainHandEvent(facade, mainHand));
        }
    }
}
