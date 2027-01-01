package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativePlayerSessionEvents;
import net.minecraft.network.Connection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.CraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Async roster readers see only players whose Bukkit facade is already published. */
@Mixin(PlayerList.class)
public abstract class PlayerFacadePublicationMixin {
    @WrapMethod(method = "placeNewPlayer")
    private void meldrite$joinEvent(Connection connection, ServerPlayer player, Operation<Void> original) {
        NativePlayerSessionEvents.connect(player, () -> original.call(connection, player));
    }
    @WrapMethod(method = "remove")
    private void meldrite$quitEvent(ServerPlayer player, Operation<Void> original) {
        NativePlayerSessionEvents.remove(player, () -> original.call(player));
    }
    @WrapMethod(method = "broadcastSystemMessage(Lnet/minecraft/network/chat/Component;Z)V")
    private void meldrite$sessionNotification(net.minecraft.network.chat.Component message, boolean overlay, Operation<Void> original) {
        NativePlayerSessionEvents.broadcast(message, overlay, text -> original.call(text, overlay));
    }
    @Inject(method = "placeNewPlayer", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"))
    private void meldrite$publishBeforeOnlineRoster(Connection connection, ServerPlayer player, CallbackInfo callback) {
        if (NativeEntityExtensions.eventsAvailable()) NativeEntityExtensions.bukkit(player);
    }
    @Inject(method = "placeNewPlayer", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private void meldrite$joined(Connection connection, ServerPlayer player, CallbackInfo callback) {
        meldrite$publishSession(player);
    }
    @Inject(method = "respawn", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Ljava/util/Map;put(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"))
    private void meldrite$respawned(ServerPlayer previous, boolean alive, CallbackInfoReturnable<ServerPlayer> callback) {
        meldrite$publishSession(previous);
    }
    @Inject(method = "remove", at = @At(value = "INVOKE", ordinal = 0, shift = At.Shift.AFTER,
            target = "Ljava/util/Map;remove(Ljava/lang/Object;)Ljava/lang/Object;"))
    private void meldrite$left(ServerPlayer player, CallbackInfo callback) {
        meldrite$publishSession(player);
    }
    @Unique
    private void meldrite$publishSession(ServerPlayer player) {
        if (Bukkit.getServer() instanceof CraftServer server) {
            server.meldrite$publishPlayer((PlayerList) (Object) this, player.getUUID());
        }
    }
}
