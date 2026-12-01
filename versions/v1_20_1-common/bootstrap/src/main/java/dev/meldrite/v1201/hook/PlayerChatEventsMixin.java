package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativePlayerChat;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.FilteredText;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Bridges validated chat inside vanilla's per-connection message chain. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class PlayerChatEventsMixin {
    @Shadow public ServerPlayer player;

    // Both filter/decorator futures complete before events. The resulting future
    // remains in vanilla's queue, including synchronous events and native delivery.
    // Loom intermediary, Forge Mojmap and Forge SRG names for the queued chat callback.
    @WrapOperation(method = "name=/^(?:method_45167|lambda\\$handleChat\\$9|m_244884_)$/", at = @At(value = "INVOKE",
            target = "Ljava/util/concurrent/CompletableFuture;thenAcceptAsync(Ljava/util/function/Consumer;Ljava/util/concurrent/Executor;)Ljava/util/concurrent/CompletableFuture;"), remap = false)
    private CompletableFuture<Void> meldrite$chatEvents(CompletableFuture<Void> ready,
            Consumer<? super Void> continuation, Executor primary,
            Operation<CompletableFuture<Void>> original,
            @Local(argsOnly = true, ordinal = 0) CompletableFuture<FilteredText> filtered,
            @Local(argsOnly = true, ordinal = 1) CompletableFuture<Component> decorated,
            @Local(argsOnly = true) PlayerChatMessage signed) {
        if (!NativeEntityExtensions.eventsAvailable() || !NativePlayerChat.hasListeners()) {
            return original.call(ready, continuation, primary);
        }
        return NativePlayerChat.chain(player, ready, continuation, primary, filtered, decorated, signed);
    }

    // Keep native spam accounting and packet validation. Only replace the final
    // broadcast when a chat listener actually changes the event's output.
    @WrapOperation(method = "broadcastChatMessage", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V"))
    private void meldrite$broadcastChat(PlayerList manager, PlayerChatMessage message,
            ServerPlayer sender, ChatType.Bound parameters, Operation<Void> original) {
        NativePlayerChat.broadcast(sender, message, parameters,
                () -> original.call(manager, message, sender, parameters));
    }
}
