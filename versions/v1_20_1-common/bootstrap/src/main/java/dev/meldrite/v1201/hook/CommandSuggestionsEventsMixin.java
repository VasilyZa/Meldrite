package dev.meldrite.v1201.hook;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeCommandSuggestions;
import dev.meldrite.v1201.compat.NativeCommandTreeEvents;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class CommandSuggestionsEventsMixin {
    @Shadow public ServerPlayer player;

    @WrapOperation(method = "handleCustomCommandSuggestions", at = @At(value = "INVOKE",
            target = "Lcom/mojang/brigadier/CommandDispatcher;getCompletionSuggestions(Lcom/mojang/brigadier/ParseResults;)Ljava/util/concurrent/CompletableFuture;"), require = 1)
    private java.util.concurrent.CompletableFuture<Suggestions> meldrite$clientProviders(
            CommandDispatcher<CommandSourceStack> dispatcher, ParseResults<CommandSourceStack> parsed,
            Operation<java.util.concurrent.CompletableFuture<Suggestions>> original) {
        return NativeCommandSuggestions.complete(player, dispatcher, parsed, original.call(dispatcher, parsed));
    }

    @Inject(method = "handleCustomCommandSuggestions", at = @At("HEAD"), cancellable = true, require = 1)
    private void meldrite$disabledSuggestions(ServerboundCommandSuggestionPacket request, CallbackInfo callback) {
        if (org.spigotmc.SpigotConfig.tabComplete < 0) callback.cancel();
    }

    // Loom intermediary, Forge Mojmap and Forge SRG names for the completion callback.
    @Inject(method = "name=/^(?:method_14365|lambda\\$handleCustomCommandSuggestions\\$2|m_184201_)$/", at = @At("HEAD"), cancellable = true, require = 1, remap = false)
    private void meldrite$sendSuggestions(ServerboundCommandSuggestionPacket request, Suggestions suggestions,
            CallbackInfo callback) {
        if (!NativeEntityExtensions.eventsAvailable()) return;
        callback.cancel();
        NativeCommandTreeEvents.sendSuggestions(player, request.getId(), request.getCommand(), suggestions);
    }
}
