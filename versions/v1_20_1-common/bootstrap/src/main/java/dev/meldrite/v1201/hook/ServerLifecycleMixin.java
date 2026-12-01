package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.bridge.HookGateway;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Native shutdown state, fallback cleanup and dedicated-process termination. */
@Mixin(MinecraftServer.class)
public abstract class ServerLifecycleMixin {
    @Unique private static final Logger MELDRITE_LOGGER = LoggerFactory.getLogger("Meldrite");
    @Unique private volatile boolean meldrite$shutdownStarted;
    @Unique private boolean meldrite$shutdownCompleted;
    @Unique private boolean meldrite$crashed;

    @Inject(method = "stopServer", at = @At("HEAD"), require = 1)
    private void meldrite$markShutdownStarted(CallbackInfo callback) {
        meldrite$shutdownStarted = true;
    }

    /** Paper-compatible lifecycle state set as soon as native shutdown begins. */
    public final boolean hasStopped() {
        return meldrite$shutdownStarted;
    }

    @Inject(method = "runServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;onServerCrash(Lnet/minecraft/CrashReport;)V"), require = 1)
    private void meldrite$recordCrash(CallbackInfo callback) {
        meldrite$crashed = true;
    }

    @WrapOperation(method = "runServer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/MinecraftServer;stopServer()V"), require = 1)
    private void meldrite$recordShutdown(MinecraftServer server, Operation<Void> original) {
        original.call(server);
        meldrite$shutdownCompleted = true;
    }

    @WrapMethod(method = "runServer")
    private void meldrite$finishDedicatedProcess(Operation<Void> original) {
        int exitCode = 1;
        try {
            original.call();
            if (meldrite$shutdownCompleted && !meldrite$crashed) exitCode = 0;
        } finally {
            if (((MinecraftServer) (Object) this).isDedicatedServer()) {
                Thread serverThread = Thread.currentThread();
                int status = exitCode;
                Thread exit = new Thread(() -> {
                    try {
                        // Forge's stopped event, config unload and onServerExit finish before join returns.
                        serverThread.join();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        MELDRITE_LOGGER.error("SERVER_JVM_EXIT_INTERRUPTED Waiting for native shutdown was interrupted", interrupted);
                        return;
                    }
                    for (Thread thread : Thread.getAllStackTraces().keySet()) {
                        if (thread != Thread.currentThread() && thread.isAlive() && !thread.isDaemon()) {
                            MELDRITE_LOGGER.info("SERVER_REMAINING_THREAD name={} state={}", thread.getName(), thread.getState());
                        }
                    }
                    MELDRITE_LOGGER.info("SERVER_JVM_EXIT Native server thread stopped, exitCode={}", status);
                    // Normal JVM shutdown runs registered hooks, including Forge's logging shutdown.
                    System.exit(status);
                }, "meldrite-server-exit");
                // Keep the JVM alive until the crash/save result reaches System.exit.
                exit.setDaemon(false);
                exit.start();
            }
        }
    }

    @Inject(method = "stopServer", at = @At("TAIL"))
    private void meldrite$shutdown(CallbackInfo callback) {
        HookGateway gateway = null;
        try { gateway = HookGateway.current(); } catch (IllegalStateException ignored) { }
        if (gateway != null) gateway.close();
    }
}
