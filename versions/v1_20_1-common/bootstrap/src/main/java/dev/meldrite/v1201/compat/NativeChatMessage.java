package dev.meldrite.v1201.compat;

import java.time.Instant;
import java.util.Objects;
import net.kyori.adventure.identity.Identity;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.minecraft.network.chat.PlayerChatMessage;

/** Converts the real signed-message metadata and edits only its unsigned presentation. */
public final class NativeChatMessage {
    private static final GsonComponentSerializer GSON = GsonComponentSerializer.gson();
    private NativeChatMessage() { }

    public static Component component(net.minecraft.network.chat.Component text) { return GSON.deserialize(net.minecraft.network.chat.Component.Serializer.toJson(Objects.requireNonNull(text))); }
    public static net.minecraft.network.chat.Component text(Component component) { return Objects.requireNonNull(net.minecraft.network.chat.Component.Serializer.fromJson(GSON.serialize(component))); }

    public static net.kyori.adventure.chat.SignedMessage adventure(PlayerChatMessage message) {
        Objects.requireNonNull(message, "message");
        return new Projection(message, message.timeStamp(), message.salt(), message.signature() == null ? null
                : net.kyori.adventure.chat.SignedMessage.signature(message.signature().bytes().clone()),
                message.unsignedContent() == null ? null : component(message.unsignedContent()),
                message.signedContent(), Identity.identity(message.sender()));
    }

    public static PlayerChatMessage nativeMessage(net.kyori.adventure.chat.SignedMessage message) {
        Objects.requireNonNull(message, "message");
        if (message instanceof Projection projection) return projection.nativeMessage();
        if (message.isSystem()) {
            var nativeMessage = PlayerChatMessage.system(message.message());
            return message.unsignedContent() == null ? nativeMessage
                    : nativeMessage.withUnsignedContent(text(message.unsignedContent()));
        }
        throw new UnsupportedOperationException("UNSUPPORTED_CAPABILITY: audience.signed-message-native-context");
    }

    /** SentMessage.send remains responsible for mask enabling and fully-filtered suppression per recipient. */
    public static PlayerChatMessage forViewer(PlayerChatMessage original, Component rendered, boolean shouldFilter) {
        if (shouldFilter && !original.filterMask().isEmpty()) return original;
        return original.withUnsignedContent(text(rendered));
    }

    private record Projection(PlayerChatMessage nativeMessage, Instant timestamp, long salt, net.kyori.adventure.chat.SignedMessage.Signature signature,
            Component unsignedContent, String message, Identity identity) implements dev.meldrite.adventure.SignedMessageContext {
        @Override public dev.meldrite.bridge.AudienceMessage.SignedChatContext nativeContext() {
            return dev.meldrite.v1201.bridge.NativeSignedChat.encode(nativeMessage);
        }
    }
}
