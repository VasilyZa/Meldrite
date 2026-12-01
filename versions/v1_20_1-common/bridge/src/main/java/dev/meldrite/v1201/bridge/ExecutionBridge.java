package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.ExecutionPort;
import net.minecraft.server.MinecraftServer;

import java.util.Objects;
import java.util.concurrent.RejectedExecutionException;

/** Adapts the native server thread, task queue and tick clock. */
public final class ExecutionBridge implements ExecutionPort {
    private final MinecraftServer server;

    public ExecutionBridge(MinecraftServer server) {
        this.server = Objects.requireNonNull(server, "server");
    }

    @Override
    public boolean isPrimaryThread() {
        return server.isSameThread();
    }

    @Override
    public void executePrimary(Runnable task) {
        Objects.requireNonNull(task, "task");
        server.executeIfPossible(() -> {
            // Native dispatch can switch to inline execution when shutdown races submission.
            if (server.isStopped() || !server.isSameThread()) {
                throw new RejectedExecutionException("Server primary execution is unavailable during shutdown");
            }
            task.run();
        });
    }

    @Override
    public long currentTick() {
        return server.getTickCount();
    }
}
