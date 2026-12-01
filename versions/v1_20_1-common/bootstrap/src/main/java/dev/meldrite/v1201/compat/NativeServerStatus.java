package dev.meldrite.v1201.compat;

import java.util.Objects;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.status.ServerStatus;

/** Binds the Loader's native status constructor during bootstrap. */
public final class NativeServerStatus {
    @FunctionalInterface
    public interface ResponseFactory {
        ServerStatus create(ServerStatus original, Component description, Optional<ServerStatus.Players> players,
                            Optional<ServerStatus.Version> version, Optional<ServerStatus.Favicon> favicon);
    }

    private static volatile ResponseFactory responseFactory;

    private NativeServerStatus() {}

    public static void bindResponseFactory(ResponseFactory factory) {
        responseFactory = Objects.requireNonNull(factory, "factory");
    }

    public static ServerStatus create(ServerStatus original, Component description, Optional<ServerStatus.Players> players,
                                      Optional<ServerStatus.Version> version, Optional<ServerStatus.Favicon> favicon) {
        return Objects.requireNonNull(responseFactory, "NATIVE_SERVER_STATUS_FACTORY_UNBOUND")
                .create(original, description, players, version, favicon);
    }
}
