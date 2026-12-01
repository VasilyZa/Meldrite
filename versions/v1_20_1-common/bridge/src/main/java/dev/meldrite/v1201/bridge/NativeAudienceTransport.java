package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.AudienceMessage;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.OutgoingChatMessage;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundBossEventPacket;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundTabListPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.BossEvent;

/** Decodes the neutral message once, then commits packets on the native server thread. */
public final class NativeAudienceTransport implements Consumer<AudienceMessage> {
    private final MinecraftServer server;

    public NativeAudienceTransport(MinecraftServer server) {
        this.server = Objects.requireNonNull(server, "server");
    }

    @Override public void accept(AudienceMessage message) {
        Objects.requireNonNull(message, "message");
        if (!server.isSameThread()) throw new IllegalStateException("ASYNC_AUDIENCE_EFFECT");
        if (message.channel() == AudienceMessage.Channel.PLAYER_CHAT) {
            sendChat(message);
            return;
        }
        List<Packet<?>> packets = packets(message);
        var target = message.target();
        if (target.kind().equals("console")) {
            if (message.channel() != AudienceMessage.Channel.SYSTEM_MESSAGE
                    && message.channel() != AudienceMessage.Channel.UNSIGNED_DECORATION) {
                throw new UnsupportedOperationException("UNSUPPORTED_AUDIENCE_CHANNEL: console/" + message.channel());
            }
            server.sendSystemMessage(component(message.components().get(0)));
            return;
        }
        List<ServerGamePacketListenerImpl> connections = connections(target);
        for (var connection : connections) for (var packet : packets) connection.send(packet);
    }

    private void sendChat(AudienceMessage message) {
        var context = message.chat().orElseThrow(() -> new IllegalArgumentException("SIGNED_CHAT_CONTEXT_REQUIRED"));
        var payload = message.components();
        int expected = context.signedMessage().isPresent() ? 0 : 1;
        if (payload.size() != expected || message.times().isPresent() || message.bossBar().isPresent()) {
            throw new IllegalArgumentException("INVALID_AUDIENCE_PAYLOAD: PLAYER_CHAT");
        }
        if (message.target().kind().equals("console")) {
            throw new UnsupportedOperationException("UNSUPPORTED_AUDIENCE_CHANNEL: console/PLAYER_CHAT");
        }
        var key = new ResourceLocation(context.type());
        var type = server.registryAccess().registryOrThrow(Registries.CHAT_TYPE).getOptional(key)
                .orElseThrow(() -> new IllegalArgumentException("UNKNOWN_CHAT_TYPE: " + key));
        var parameters = new ChatType.Bound(type, component(context.name()), context.targetName()
                .map(NativeAudienceTransport::component).orElse(null));
        var signed = context.signedMessage().map(NativeSignedChat::decode).orElse(null);
        var outgoing = signed == null ? new OutgoingChatMessage.Disguised(component(payload.get(0)))
                : OutgoingChatMessage.create(signed);
        var sender = signed == null ? null : server.getPlayerList().getPlayer(signed.sender());
        for (var connection : connections(message.target())) {
            boolean filter = sender == null || sender.shouldFilterMessageTo(connection.player);
            connection.player.sendChatMessage(outgoing, filter, parameters);
        }
    }

    private List<ServerGamePacketListenerImpl> connections(AudienceMessage.Target target) {
        if (target.kind().equals("broadcast")) {
            return server.getPlayerList().getPlayers().stream()
                    .map(player -> player.connection)
                    .filter(connection -> connection != null && connection.isAcceptingMessages()).toList();
        }
        if (!target.kind().equals("player")) {
            throw new IllegalArgumentException("UNKNOWN_AUDIENCE_KIND: " + target.kind());
        }
        var player = server.getPlayerList().getPlayer(UUID.fromString(target.identity()));
        if (player == null || player.connection == null || !player.connection.isAcceptingMessages()
                || target.generation() != 0 && target.generation() != (long) player.getId() + 1) {
            throw new IllegalStateException("STALE_AUDIENCE");
        }
        return List.of(player.connection);
    }

    private static List<Packet<?>> packets(AudienceMessage message) {
        var channel = message.channel();
        int count = switch (channel) {
            case SYSTEM_MESSAGE, UNSIGNED_DECORATION, ACTION_BAR, BOSSBAR_ADD, BOSSBAR_UPDATE -> 1;
            case TITLE, TAB_HEADER_FOOTER -> 2;
            case TITLE_CLEAR, TITLE_RESET, BOSSBAR_REMOVE -> 0;
            case PLAYER_CHAT -> throw new IllegalArgumentException("SIGNED_CHAT_REQUIRES_RECIPIENT_TRANSPORT");
        };
        var payload = message.components();
        boolean bossBar = channel == AudienceMessage.Channel.BOSSBAR_ADD
                || channel == AudienceMessage.Channel.BOSSBAR_UPDATE || channel == AudienceMessage.Channel.BOSSBAR_REMOVE;
        if (payload.size() != count || message.bossBar().isPresent() != bossBar
                || message.times().isPresent() && channel != AudienceMessage.Channel.TITLE) {
            throw new IllegalArgumentException("INVALID_AUDIENCE_PAYLOAD: " + channel);
        }
        List<Component> components = payload.stream().map(NativeAudienceTransport::component).toList();
        List<Packet<?>> result = new ArrayList<>();
        switch (channel) {
            case SYSTEM_MESSAGE, UNSIGNED_DECORATION -> result.add(new ClientboundSystemChatPacket(components.get(0), false));
            case ACTION_BAR -> result.add(new ClientboundSetActionBarTextPacket(components.get(0)));
            case TITLE -> {
                message.times().ifPresent(times -> result.add(new ClientboundSetTitlesAnimationPacket(
                        ticks(times.fadeIn()), ticks(times.stay()), ticks(times.fadeOut()))));
                result.add(new ClientboundSetTitleTextPacket(components.get(0)));
                result.add(new ClientboundSetSubtitleTextPacket(components.get(1)));
            }
            case TITLE_CLEAR, TITLE_RESET -> result.add(new ClientboundClearTitlesPacket(channel == AudienceMessage.Channel.TITLE_RESET));
            case TAB_HEADER_FOOTER -> result.add(new ClientboundTabListPacket(components.get(0), components.get(1)));
            case BOSSBAR_REMOVE -> result.add(ClientboundBossEventPacket.createRemovePacket(message.bossBar().orElseThrow().id()));
            case BOSSBAR_ADD, BOSSBAR_UPDATE -> {
                var bar = bossBar(message.bossBar().orElseThrow(), components.get(0));
                if (channel == AudienceMessage.Channel.BOSSBAR_ADD) result.add(ClientboundBossEventPacket.createAddPacket(bar));
                else {
                    result.add(ClientboundBossEventPacket.createUpdateNamePacket(bar));
                    result.add(ClientboundBossEventPacket.createUpdateProgressPacket(bar));
                    result.add(ClientboundBossEventPacket.createUpdateStylePacket(bar));
                    result.add(ClientboundBossEventPacket.createUpdatePropertiesPacket(bar));
                }
            }
            case PLAYER_CHAT -> throw new IllegalArgumentException("SIGNED_CHAT_REQUIRES_RECIPIENT_TRANSPORT");
        }
        return result;
    }

    private static Component component(byte[] bytes) {
        Component component = Component.Serializer.fromJson(new String(bytes, StandardCharsets.UTF_8));
        if (component == null) throw new IllegalArgumentException("INVALID_AUDIENCE_COMPONENT");
        return component;
    }

    private static int ticks(Duration duration) {
        return Math.toIntExact(duration.dividedBy(Duration.ofMillis(50)));
    }

    private static BossEvent bossBar(AudienceMessage.BossBarState state, Component name) {
        var bar = new BossEvent(state.id(), name, BossEvent.BossBarColor.valueOf(state.color()),
                BossEvent.BossBarOverlay.valueOf(state.overlay())) { };
        bar.setProgress(state.progress());
        for (String flag : state.flags()) {
            switch (flag) {
                case "DARKEN_SCREEN" -> bar.setDarkenScreen(true);
                case "PLAY_BOSS_MUSIC" -> bar.setPlayBossMusic(true);
                case "CREATE_WORLD_FOG" -> bar.setCreateWorldFog(true);
                default -> throw new IllegalArgumentException("UNKNOWN_BOSSBAR_FLAG: " + flag);
            }
        }
        return bar;
    }
}
