package dev.meldrite.v1201.compat;

import com.mojang.authlib.GameProfile;
import dev.meldrite.paper.facade.PlayerProfileAdapter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerPreLoginEvent;

/** Owns bounded pre-login callbacks separately from plugin task and pure-computation workers. */
public final class NativePlayerLoginEvents implements AutoCloseable {
    private static final boolean FAST_PATH = !Boolean.getBoolean("meldrite.login.prelogin-fast-path.disabled");
    private static volatile NativePlayerLoginEvents binding;
    private static final ThreadLocal<List<Runnable>> DUPLICATE_DISCONNECTS = new ThreadLocal<>();
    private final MinecraftServer server;
    private final ThreadPoolExecutor executor;
    private final Set<FutureTask<AsyncPlayerPreLoginEvent>> pending = ConcurrentHashMap.newKeySet();

    public interface HandshakeClient {
        void meldrite$setLoginHostname(String hostname);
    }

    public record Admission(ServerPlayer player, List<Runnable> duplicateDisconnects) {
        public Admission { duplicateDisconnects = List.copyOf(duplicateDisconnects); }

        public void commit() {
            for (var disconnect : duplicateDisconnects) disconnect.run();
        }
    }

    /** Creates the native player once and retains duplicate kicks until native placement accepts it. */
    public static Admission prepare(PlayerList players, GameProfile profile) {
        List<Runnable> previous = DUPLICATE_DISCONNECTS.get();
        var disconnects = new ArrayList<Runnable>();
        DUPLICATE_DISCONNECTS.set(disconnects);
        try {
            return new Admission(players.getPlayerForLogin(profile), disconnects);
        } finally {
            if (previous == null) DUPLICATE_DISCONNECTS.remove();
            else DUPLICATE_DISCONNECTS.set(previous);
        }
    }

    public static void disconnectDuplicate(Runnable disconnect) {
        var pending = DUPLICATE_DISCONNECTS.get();
        if (pending == null) disconnect.run();
        else pending.add(disconnect);
    }

    private NativePlayerLoginEvents(MinecraftServer server) {
        this.server = server;
        var sequence = new AtomicInteger();
        int threads = Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors()));
        executor = new ThreadPoolExecutor(threads, threads, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(128), task -> {
                    var thread = new Thread(task, "Meldrite login worker #" + sequence.incrementAndGet());
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
    }

    public static NativePlayerLoginEvents bind(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("PLAYER_LOGIN_BIND_OFF_PRIMARY");
        if (binding != null) throw new IllegalStateException("PLAYER_LOGIN_ALREADY_BOUND");
        var service = new NativePlayerLoginEvents(server);
        binding = service;
        return service;
    }

    /** Read the live handler lists for every new connection so plugin reloads take effect. */
    static boolean canSkipPreLogin() {
        return FAST_PATH && AsyncPlayerPreLoginEvent.getHandlerList().getRegisteredListeners().length == 0
                && PlayerPreLoginEvent.getHandlerList().getRegisteredListeners().length == 0;
    }

    /** An empty result means there were no pre-login callbacks and native admission can continue now. */
    public static Optional<FutureTask<AsyncPlayerPreLoginEvent>> beginPreLogin(MinecraftServer server,
                                                                             Connection connection,
                                                                             GameProfile profile, String hostname) {
        var service = binding;
        if (service == null || service.server != server) throw new IllegalStateException("PLAYER_LOGIN_UNBOUND");
        InetAddress address = address(connection.getRemoteAddress());
        InetAddress rawAddress = rawAddress(connection);
        if (canSkipPreLogin()) {
            if (!profile.isComplete()) throw new IllegalStateException("PLAYER_LOGIN_PROFILE_INCOMPLETE");
            return Optional.empty();
        }
        GameProfile copy = PlayerProfileAdapter.copy(profile);
        var task = new FutureTask<AsyncPlayerPreLoginEvent>(() -> {
            var event = new AsyncPlayerPreLoginEvent(copy.getName(), address, rawAddress, copy.getId(),
                    new PlayerProfileAdapter(copy), hostname);
            Bukkit.getPluginManager().callEvent(event);
            return event;
        }) {
            @Override protected void done() { service.pending.remove(this); }
        };
        service.pending.add(task);
        try {
            service.executor.execute(task);
        } catch (RuntimeException failure) {
            task.cancel(false);
            throw failure;
        }
        return Optional.of(task);
    }

    public static void cancel(FutureTask<AsyncPlayerPreLoginEvent> task) {
        if (task == null) return;
        task.cancel(true);
        var service = binding;
        if (service != null) service.executor.remove(task);
    }

    /** The deprecated synchronous event may change an asynchronous rejection on the server thread. */
    public static Component preLogin(AsyncPlayerPreLoginEvent asynchronous) {
        if (PlayerPreLoginEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return asynchronous.getLoginResult() == AsyncPlayerPreLoginEvent.Result.ALLOWED
                    ? null : NativeChatMessage.text(asynchronous.kickMessage());
        }
        var event = new PlayerPreLoginEvent(asynchronous.getName(), asynchronous.getAddress(), asynchronous.getUniqueId());
        if (asynchronous.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            event.disallow(asynchronous.getResult(), asynchronous.kickMessage());
        }
        Bukkit.getPluginManager().callEvent(event);
        return event.getResult() == PlayerPreLoginEvent.Result.ALLOWED ? null : NativeChatMessage.text(event.kickMessage());
    }

    public static Component login(ServerPlayer player, Connection connection, String hostname, Component nativeRejection) {
        var facade = (Player) NativeEntityExtensions.bukkit(player);
        var event = new PlayerLoginEvent(facade, hostname, address(connection.getRemoteAddress()), rawAddress(connection));
        if (nativeRejection != null) event.disallow(reason(nativeRejection), NativeChatMessage.component(nativeRejection));
        Bukkit.getPluginManager().callEvent(event);
        return event.getResult() == PlayerLoginEvent.Result.ALLOWED ? null : NativeChatMessage.text(event.kickMessage());
    }

    private static PlayerLoginEvent.Result reason(Component rejection) {
        if (rejection.getContents() instanceof TranslatableContents translated) {
            String key = translated.getKey();
            if (key.startsWith("multiplayer.disconnect.banned")) return PlayerLoginEvent.Result.KICK_BANNED;
            if (key.equals("multiplayer.disconnect.not_whitelisted")) return PlayerLoginEvent.Result.KICK_WHITELIST;
            if (key.equals("multiplayer.disconnect.server_full")) return PlayerLoginEvent.Result.KICK_FULL;
        }
        return PlayerLoginEvent.Result.KICK_OTHER;
    }

    private static InetAddress rawAddress(Connection connection) {
        var channel = ((NativeConnectionAccess) connection).meldrite$channel();
        return address(channel == null ? connection.getRemoteAddress() : channel.remoteAddress());
    }

    private static InetAddress address(SocketAddress remote) {
        if (remote instanceof InetSocketAddress socket && socket.getAddress() != null) return socket.getAddress();
        if (remote instanceof io.netty.channel.local.LocalAddress) return InetAddress.getLoopbackAddress();
        throw new IllegalArgumentException("PLAYER_LOGIN_ADDRESS_UNAVAILABLE " + remote);
    }

    @Override public void close() {
        if (!server.isSameThread()) throw new IllegalStateException("PLAYER_LOGIN_CLOSE_OFF_PRIMARY");
        if (binding == this) binding = null;
        for (var task : pending) task.cancel(true);
        executor.shutdownNow();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("PLAYER_LOGIN_WORKERS_DID_NOT_STOP active=" + executor.getActiveCount());
            }
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("PLAYER_LOGIN_CLOSE_INTERRUPTED", failure);
        }
    }
}
