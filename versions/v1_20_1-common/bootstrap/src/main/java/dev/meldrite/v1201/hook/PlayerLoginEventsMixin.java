package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.authlib.GameProfile;
import dev.meldrite.paper.facade.PlayerProfileAdapter;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.compat.NativePlayerLoginEvents;
import java.net.SocketAddress;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.util.RandomSource;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs plugin admission after native authentication and Loader negotiation have completed. */
@Mixin(ServerLoginPacketListenerImpl.class)
public abstract class PlayerLoginEventsMixin implements NativePlayerLoginEvents.HandshakeClient {
    @Unique private static final Logger MELDRITE_LOGIN_LOGGER = LoggerFactory.getLogger("Meldrite.Login");
    @Shadow @Final private MinecraftServer server;
    @Shadow @Final private Connection connection;
    @Shadow private GameProfile gameProfile;
    @Shadow protected abstract GameProfile createFakeProfile(GameProfile original);
    @Shadow public abstract void disconnect(Component reason);
    @Unique private String meldrite$hostname = "";
    @Unique private volatile FutureTask<AsyncPlayerPreLoginEvent> meldrite$preLogin;
    @Unique private boolean meldrite$preLoginAccepted;
    @Unique private NativePlayerLoginEvents.Admission meldrite$admission;

    // Netty constructs listeners on different event loops, but vanilla shares one LegacyRandomSource.
    @WrapOperation(method = "<init>(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/network/Connection;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/RandomSource;nextInt()I"), require = 1, allow = 1)
    private int meldrite$loginChallenge(RandomSource random, Operation<Integer> original) {
        synchronized (random) {
            return original.call(random);
        }
    }

    @Override public void meldrite$setLoginHostname(String hostname) { meldrite$hostname = hostname; }

    @Inject(method = "handleAcceptedLogin", at = @At("HEAD"), cancellable = true)
    private void meldrite$preLogin(CallbackInfo callback) {
        if (!NativeEntityExtensions.eventsAvailable() || meldrite$preLoginAccepted) return;
        if (!connection.isConnected()) {
            NativePlayerLoginEvents.cancel(meldrite$preLogin);
            callback.cancel();
            return;
        }
        try {
            if (meldrite$preLogin == null) {
                if (!gameProfile.isComplete()) gameProfile = createFakeProfile(gameProfile);
                meldrite$preLogin = NativePlayerLoginEvents.submit(server, connection, gameProfile, meldrite$hostname);
            }
            if (!meldrite$preLogin.isDone()) {
                callback.cancel();
                return;
            }
            var event = meldrite$preLogin.get();
            Component rejection = NativePlayerLoginEvents.preLogin(event);
            if (rejection != null) {
                disconnect(rejection);
                callback.cancel();
                return;
            }
            gameProfile = PlayerProfileAdapter.from(event.getPlayerProfile());
            if (!gameProfile.isComplete()) throw new IllegalStateException("PLAYER_LOGIN_PROFILE_INCOMPLETE");
            meldrite$preLoginAccepted = true;
        } catch (ExecutionException failure) {
            meldrite$failLogin(failure.getCause());
            callback.cancel();
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            meldrite$failLogin(failure);
            callback.cancel();
        } catch (RuntimeException failure) {
            if (!(failure instanceof CancellationException) || connection.isConnected()) meldrite$failLogin(failure);
            callback.cancel();
        }
    }

    @WrapOperation(method = "handleAcceptedLogin", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/players/PlayerList;canPlayerLogin(Ljava/net/SocketAddress;Lcom/mojang/authlib/GameProfile;)Lnet/minecraft/network/chat/Component;"))
    private Component meldrite$login(PlayerList players, SocketAddress address, GameProfile profile,
                                    Operation<Component> original) {
        Component rejection = original.call(players, address, profile);
        if (!NativeEntityExtensions.eventsAvailable()) return rejection;
        try {
            var admission = NativePlayerLoginEvents.prepare(players, profile);
            Component result = NativePlayerLoginEvents.login(admission.player(), connection, meldrite$hostname, rejection);
            if (result == null) meldrite$admission = admission;
            return result;
        } catch (RuntimeException failure) {
            MELDRITE_LOGIN_LOGGER.error("Couldn't prepare player admission for {}", profile, failure);
            return Component.translatable("multiplayer.disconnect.invalid_player_data");
        }
    }

    @WrapOperation(method = "handleAcceptedLogin", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/server/players/PlayerList;getPlayerForLogin(Lcom/mojang/authlib/GameProfile;)Lnet/minecraft/server/level/ServerPlayer;"))
    private ServerPlayer meldrite$reuseLoginPlayer(PlayerList players, GameProfile profile, Operation<ServerPlayer> original) {
        var admission = meldrite$admission;
        if (admission == null) return original.call(players, profile);
        meldrite$admission = null;
        admission.commit();
        return admission.player();
    }

    @Inject(method = {"disconnect", "onDisconnect"}, at = @At("HEAD"))
    private void meldrite$cancelLogin(Component reason, CallbackInfo callback) {
        NativePlayerLoginEvents.cancel(meldrite$preLogin);
        meldrite$admission = null;
    }

    @Unique private void meldrite$failLogin(Throwable failure) {
        MELDRITE_LOGIN_LOGGER.error("Plugin admission failed for {}", gameProfile, failure);
        disconnect(Component.translatable("multiplayer.disconnect.invalid_player_data"));
    }
}
