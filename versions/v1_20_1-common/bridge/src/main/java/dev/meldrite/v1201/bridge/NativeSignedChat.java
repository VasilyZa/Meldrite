package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.AudienceMessage.SignedChatContext;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import net.minecraft.ReportedException;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.PlayerChatMessage;

/** Uses Minecraft's complete message codec, including the link, last-seen signatures and filter mask. */
public final class NativeSignedChat {
    private static final String FORMAT = "minecraft:player_chat/1.20.1";

    private NativeSignedChat() { }

    public static SignedChatContext encode(PlayerChatMessage message) {
        var encoded = PlayerChatMessage.MAP_CODEC.codec().encodeStart(NbtOps.INSTANCE,
                Objects.requireNonNull(message, "message"));
        var tag = encoded.result().orElseThrow(() -> new IllegalArgumentException(
                "SIGNED_CHAT_ENCODE_FAILED " + encoded.error()));
        if (!(tag instanceof CompoundTag compound)) throw new IllegalStateException("SIGNED_CHAT_CODEC_ROOT");
        var bytes = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(bytes)) {
            NbtIo.write(compound, output);
        } catch (IOException failure) {
            throw new UncheckedIOException("SIGNED_CHAT_ENCODE_FAILED", failure);
        }
        return new SignedChatContext(FORMAT, bytes.toByteArray());
    }

    public static PlayerChatMessage decode(SignedChatContext context) {
        Objects.requireNonNull(context, "context");
        if (!FORMAT.equals(context.format())) throw new IllegalArgumentException("SIGNED_CHAT_FORMAT_MISMATCH " + context.format());
        try (var input = new DataInputStream(new ByteArrayInputStream(context.payload()))) {
            CompoundTag tag = NbtIo.read(input);
            if (tag == null || input.read() != -1) throw new IllegalArgumentException("INVALID_SIGNED_CHAT_NBT");
            var decoded = PlayerChatMessage.MAP_CODEC.codec().parse(NbtOps.INSTANCE, tag);
            return decoded.result().orElseThrow(() -> new IllegalArgumentException(
                    "SIGNED_CHAT_DECODE_FAILED " + decoded.error()));
        } catch (IOException failure) {
            throw new UncheckedIOException("SIGNED_CHAT_DECODE_FAILED", failure);
        } catch (ReportedException failure) {
            // NbtIo wraps malformed tag contents in a native crash report.
            if (failure.getCause() instanceof IOException cause) {
                throw new UncheckedIOException("SIGNED_CHAT_DECODE_FAILED", cause);
            }
            throw failure;
        }
    }
}
