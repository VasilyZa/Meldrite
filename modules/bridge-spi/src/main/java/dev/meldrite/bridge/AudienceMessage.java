package dev.meldrite.bridge;
import java.time.Duration;
import java.util.*;
/** Serialized network boundary only; component semantics live in the shared Adventure service. */
public record AudienceMessage(Target target,Channel channel,List<byte[]> components,Optional<TitleTimes> times,Optional<BossBarState> bossBar,Optional<ChatContext> chat) {
    public enum Channel { SYSTEM_MESSAGE, UNSIGNED_DECORATION, PLAYER_CHAT, ACTION_BAR, TITLE, TITLE_CLEAR, TITLE_RESET, TAB_HEADER_FOOTER, BOSSBAR_ADD, BOSSBAR_UPDATE, BOSSBAR_REMOVE }
    public record Target(String kind,String identity,long generation){
        public Target{Objects.requireNonNull(kind);Objects.requireNonNull(identity);if(kind.isBlank()||identity.isBlank()||generation<0)throw new IllegalArgumentException("Invalid audience target");}
    }
    public record TitleTimes(Duration fadeIn,Duration stay,Duration fadeOut){
        public TitleTimes{Objects.requireNonNull(fadeIn);Objects.requireNonNull(stay);Objects.requireNonNull(fadeOut);if(fadeIn.isNegative()||stay.isNegative()||fadeOut.isNegative())throw new IllegalArgumentException("Negative title timing");}
    }
    public record BossBarState(UUID id,float progress,String color,String overlay,Set<String> flags){
        public BossBarState{Objects.requireNonNull(id);Objects.requireNonNull(color);Objects.requireNonNull(overlay);flags=Set.copyOf(flags);if(!Float.isFinite(progress)||progress<0||progress>1)throw new IllegalArgumentException("Invalid progress");}
    }
    /** A Target-owned encoding preserves metadata absent from the public signed-message API. */
    public record SignedChatContext(String format, byte[] payload) {
        public SignedChatContext {
            Objects.requireNonNull(format, "format");
            if (format.isBlank()) throw new IllegalArgumentException("Empty signed chat format");
            payload = Objects.requireNonNull(payload, "payload").clone();
            if (payload.length == 0) throw new IllegalArgumentException("Empty signed chat context");
        }
        @Override public byte[] payload() { return payload.clone(); }
    }
    public record ChatContext(String type, byte[] name, Optional<byte[]> targetName, Optional<SignedChatContext> signedMessage) {
        public ChatContext {
            Objects.requireNonNull(type, "type");
            if (type.isBlank()) throw new IllegalArgumentException("Empty chat type");
            name = Objects.requireNonNull(name, "name").clone();
            targetName = Objects.requireNonNull(targetName, "targetName").map(byte[]::clone);
            Objects.requireNonNull(signedMessage, "signedMessage");
        }
        @Override public byte[] name() { return name.clone(); }
        @Override public Optional<byte[]> targetName() { return targetName.map(byte[]::clone); }
    }
    public AudienceMessage(Target target, Channel channel, List<byte[]> components, Optional<TitleTimes> times,
            Optional<BossBarState> bossBar) {
        this(target, channel, components, times, bossBar, Optional.empty());
    }
    public AudienceMessage{
        Objects.requireNonNull(target);Objects.requireNonNull(channel);Objects.requireNonNull(times);Objects.requireNonNull(bossBar);Objects.requireNonNull(chat);
        components=components.stream().map(byte[]::clone).toList();
        if ((channel == Channel.PLAYER_CHAT) != chat.isPresent()) {
            throw new IllegalArgumentException("CHAT_CONTEXT_CHANNEL_MISMATCH");
        }
    }
    @Override public List<byte[]> components(){return components.stream().map(byte[]::clone).toList();}
}
