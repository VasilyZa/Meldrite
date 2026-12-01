package dev.meldrite.v1201.compat;

import java.util.Objects;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Bridges session events while retaining native notification text when listeners leave it unchanged. */
public final class NativePlayerSessionEvents {
    private static final class Join {
        Notification notification;
    }
    private static final class Quit {
        final ServerPlayer player;
        boolean dispatched;
        Quit(ServerPlayer player) { this.player = player; }
    }
    private record Notification(net.minecraft.network.chat.Component text, Consumer<net.minecraft.network.chat.Component> send) {
        Component component() { return text == null ? null : GsonComponentSerializer.gson().deserialize(net.minecraft.network.chat.Component.Serializer.toJson(text)); }
        void deliver(Component message) {
            if (message == null || message.equals(Component.empty())) return;
            net.minecraft.network.chat.Component output = Objects.equals(component(), message) ? text : net.minecraft.network.chat.Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(message));
            if (output != null && !output.getString().isEmpty()) send.accept(output);
        }
    }
    private static final ThreadLocal<Join> JOIN = new ThreadLocal<>();
    private static final ThreadLocal<Quit> QUIT = new ThreadLocal<>();
    private NativePlayerSessionEvents() { }

    public static void connect(ServerPlayer player, Runnable original) {
        if (!NativeEntityExtensions.eventsAvailable()) { original.run(); return; }
        var previous = JOIN.get(); var join = new Join(); JOIN.set(join);
        try { original.run(); }
        finally { if (previous == null) JOIN.remove(); else JOIN.set(previous); }
        // Listeners need both the authoritative online roster and the usable play connection.
        if (!online(player) || player.connection == null || !player.connection.isAcceptingMessages()) return;
        Player facade = (Player) NativeEntityExtensions.bukkit(player);
        var event = new PlayerJoinEvent(facade, join.notification == null ? null : join.notification.component());
        facade.getServer().getPluginManager().callEvent(event);
        if (join.notification != null) join.notification.deliver(event.joinMessage());
        else notification(player, null).deliver(event.joinMessage());
    }

    public static void disconnect(ServerPlayer player, Runnable original) {
        if (!NativeEntityExtensions.eventsAvailable() || !online(player)) { original.run(); return; }
        var previous = QUIT.get(); QUIT.set(new Quit(player));
        try { original.run(); }
        finally { if (previous == null) QUIT.remove(); else QUIT.set(previous); }
    }

    public static void remove(ServerPlayer player, Runnable original) {
        if (!NativeEntityExtensions.eventsAvailable() || !online(player)) {
            original.run();
            NativeEntitySchedulerLifecycle.loggedOut(player);
            return;
        }
        var previous = QUIT.get();
        var quit = previous != null && previous.player == player ? previous : new Quit(player);
        QUIT.set(quit);
        try {
            dispatchQuit(quit, notification(player, null));
            original.run();
            NativeEntitySchedulerLifecycle.loggedOut(player);
        } finally {
            if (previous == null) QUIT.remove(); else QUIT.set(previous);
        }
    }

    /** Observes only the session's join/leave notification; other broadcasts run immediately. */
    public static void broadcast(net.minecraft.network.chat.Component message, boolean overlay, Consumer<net.minecraft.network.chat.Component> original) {
        if (!overlay && message.getContents() instanceof TranslatableContents translated) {
            var join = JOIN.get();
            if (join != null && join.notification == null && (translated.getKey().equals("multiplayer.player.joined")
                    || translated.getKey().equals("multiplayer.player.joined.renamed"))) {
                join.notification = new Notification(message, original); return;
            }
            var quit = QUIT.get();
            if (quit != null && !quit.dispatched && translated.getKey().equals("multiplayer.player.left")) {
                dispatchQuit(quit, new Notification(message, original)); return;
            }
        }
        original.accept(message);
    }

    private static void dispatchQuit(Quit quit, Notification notification) {
        if (quit.dispatched) return;
        quit.dispatched = true;
        Player facade = (Player) NativeEntityExtensions.bukkit(quit.player);
        var state = ((PaperPlayerAccess) quit.player).meldrite$playerState();
        var event = new PlayerQuitEvent(facade, state.kickLeaveMessageSet ? state.kickLeaveMessage : notification.component());
        facade.getServer().getPluginManager().callEvent(event);
        notification.deliver(event.quitMessage());
    }
    private static Notification notification(ServerPlayer player, net.minecraft.network.chat.Component message) {
        return new Notification(message, text -> player.getServer().getPlayerList().broadcastSystemMessage(text, false));
    }
    private static boolean online(ServerPlayer player) {
        return player.getServer().getPlayerList().getPlayer(player.getUUID()) == player;
    }
}
