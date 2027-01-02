package dev.meldrite.v1201.compat;

import dev.meldrite.paper.facade.IndexedMessenger;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket;
import net.minecraft.server.level.ServerPlayer;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;
import org.bukkit.plugin.messaging.ChannelNameTooLongException;
import org.bukkit.plugin.messaging.Messenger;
import org.bukkit.plugin.messaging.StandardMessenger;

/** Observes loader payloads without advancing, retaining or releasing their buffers. */
public final class NativePluginChannels {
    private static final boolean FILTER_ON_RECEIVE =
            Boolean.getBoolean("meldrite.performance.plugin-messages.filter-on-receive")
                    && !Boolean.getBoolean("meldrite.performance.disabled");

    private static final byte[] EMPTY = new byte[0];
    private static final LongAdder COPIED_BYTES = new LongAdder();
    private static final LongAdder UNOBSERVED = new LongAdder();
    private static final LongAdder OVERSIZED = new LongAdder();
    private static final long WARNING_INTERVAL = Duration.ofSeconds(10).toNanos();
    // Oversize delivery is always on the primary thread.
    private static long lastWarning;
    private static boolean warned;
    private static long suppressed;

    private NativePluginChannels() { }

    public static String statistics() {
        return "plugin messages: copied bytes=" + COPIED_BYTES.sum() + ", unsubscribed=" + UNOBSERVED.sum()
                + ", oversized=" + OVERSIZED.sum();
    }

    public static void receive(ServerPlayer player, ServerboundCustomPayloadPacket packet) {
        var identifier = packet.getIdentifier();
        boolean vanilla = identifier.getNamespace().equals("minecraft");
        String path = identifier.getPath();
        if (vanilla && path.equals("brand")) {
            String brand;
            try { brand = new FriendlyByteBuf(packet.getData().duplicate()).readUtf(32767); }
            catch (RuntimeException malformedBrand) { return; }
            player.server.execute(() -> ((PaperPlayerAccess) player).meldrite$playerState().clientBrand = brand);
            return;
        }
        boolean register = vanilla && path.equals("register");
        if (register || (vanilla && path.equals("unregister"))) {
            byte[] bytes = copy(packet);
            player.server.execute(() -> changeChannels(player, bytes, register));
            return;
        }

        // ResourceLocation already enforces the allowed characters. An overlong name
        // can never become a Bukkit subscription, even if registrations change later.
        if (identifier.getNamespace().length() + 1 + path.length() > Messenger.MAX_CHANNEL_SIZE) {
            UNOBSERVED.increment();
            return;
        }
        String channel = identifier.toString();
        // By default a plugin can subscribe between Netty receipt and main-thread delivery.
        // A second lookup on delivery also observes any intervening unregistration.
        if (FILTER_ON_RECEIVE || (player.server.isSameThread() && !player.server.scheduleExecutables())) {
            var messenger = NativeEntityExtensions.channelMessenger();
            if (messenger != null && !messenger.hasIncomingChannel(channel)) {
                UNOBSERVED.increment();
                return;
            }
        }
        int size = packet.getData().readableBytes();
        if (size > Messenger.MAX_MESSAGE_SIZE) {
            // Preserve subscription timing and diagnostics, but Bukkit can never use these bytes.
            player.server.execute(() -> dispatch(player, channel, null, size));
        } else {
            byte[] bytes = copy(packet);
            player.server.execute(() -> dispatch(player, channel, bytes, size));
        }
    }

    private static byte[] copy(ServerboundCustomPayloadPacket packet) {
        var data = packet.getData();
        int size = data.readableBytes();
        if (size == 0) return EMPTY;
        byte[] bytes = new byte[size];
        data.getBytes(data.readerIndex(), bytes);
        COPIED_BYTES.add(size);
        return bytes;
    }

    private static boolean subscribed(Messenger messenger, String channel) {
        if (messenger instanceof IndexedMessenger indexed) return indexed.hasIncomingChannel(channel);
        try {
            // Match the normalization performed by StandardMessenger.dispatchIncomingMessage,
            // including the bidirectional BungeeCord alias.
            String name = messenger.getClass() == StandardMessenger.class
                    ? StandardMessenger.validateAndCorrectChannel(channel) : channel;
            return !messenger.getIncomingChannelRegistrations(name).isEmpty();
        } catch (IllegalArgumentException | ChannelNameTooLongException nativeOnlyChannel) {
            return false;
        }
    }

    private static void dispatch(ServerPlayer player, String channel, byte[] bytes, int size) {
        var indexed = NativeEntityExtensions.channelMessenger();
        if (indexed != null && !indexed.hasIncomingChannel(channel)) {
            UNOBSERVED.increment();
            return;
        }
        var facade = (CraftPlayer) NativeEntityExtensions.bukkit(player);
        var messenger = facade.getServer().getMessenger();
        if (messenger != indexed && !subscribed(messenger, channel)) {
            UNOBSERVED.increment();
            return;
        }
        if (size > Messenger.MAX_MESSAGE_SIZE) {
            OVERSIZED.increment();
            long now = System.nanoTime();
            if (!warned || now - lastWarning >= WARNING_INTERVAL) {
                facade.getServer().getLogger().warning("Ignoring oversized Bukkit plugin message on " + channel
                        + ": " + size + " bytes (similar warnings suppressed: " + suppressed + ")");
                lastWarning = now;
                warned = true;
                suppressed = 0;
            } else suppressed++;
            return;
        }
        messenger.dispatchIncomingMessage(facade, channel, java.util.Objects.requireNonNull(bytes));
    }

    private static void changeChannels(ServerPlayer player, byte[] bytes, boolean register) {
        var facade = (CraftPlayer) NativeEntityExtensions.bukkit(player);
        String channels = new String(bytes, StandardCharsets.UTF_8);
        for (int start = 0; start < channels.length();) {
            int end = channels.indexOf('\u0000', start);
            if (end < 0) end = channels.length();
            String name = end == start ? null : channels.substring(start, end);
            start = end + 1;
            if (name == null) continue;
            try { StandardMessenger.validateAndCorrectChannel(name); }
            catch (IllegalArgumentException | ChannelNameTooLongException nativeOnlyChannel) { continue; }
            if (register) facade.addChannel(name); else facade.removeChannel(name);
        }
    }
}
