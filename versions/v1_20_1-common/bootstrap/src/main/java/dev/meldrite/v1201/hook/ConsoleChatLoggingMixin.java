package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.console.ConsoleLogging;
import dev.meldrite.v1201.console.NativeConsoleChat;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Marks both trust branches of Minecraft's log without changing chat decoration or delivery. */
@Mixin(MinecraftServer.class)
public abstract class ConsoleChatLoggingMixin implements NativeConsoleChat {
    @Shadow @Final private static Logger LOGGER;

    @WrapOperation(method = "logChatMessage", at = @At(value = "INVOKE",
            target = "Lorg/slf4j/Logger;info(Ljava/lang/String;Ljava/lang/Object;Ljava/lang/Object;)V", remap = false), require = 1)
    private void meldrite$markUntrustedChat(Logger logger, String format, Object prefix, Object message, Operation<Void> original) {
        logger.info(ConsoleLogging.chatMarker(), format, prefix, message);
    }

    @WrapOperation(method = "logChatMessage", at = @At(value = "INVOKE",
            target = "Lorg/slf4j/Logger;info(Ljava/lang/String;Ljava/lang/Object;)V", remap = false), require = 1)
    private void meldrite$markTrustedChat(Logger logger, String format, Object message, Operation<Void> original) {
        logger.info(ConsoleLogging.chatMarker(), format, message);
    }

    @Override public void meldrite$logChatFeedback(Component message) {
        LOGGER.info(ConsoleLogging.chatMarker(), message.getString());
    }
}
