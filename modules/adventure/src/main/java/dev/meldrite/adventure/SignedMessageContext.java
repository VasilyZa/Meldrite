package dev.meldrite.adventure;

import dev.meldrite.bridge.AudienceMessage.SignedChatContext;
import net.kyori.adventure.chat.SignedMessage;

/** Signed messages projected by a Target retain its complete native transport context. */
public interface SignedMessageContext extends SignedMessage {
    SignedChatContext nativeContext();
}
