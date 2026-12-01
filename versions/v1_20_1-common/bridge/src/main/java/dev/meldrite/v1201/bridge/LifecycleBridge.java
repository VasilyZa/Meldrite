package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.ServerLifecyclePort;
import net.minecraft.server.MinecraftServer;

import java.util.ArrayList;
import java.util.Objects;

/**
 * Owns one server's one-shot lifecycle callbacks. Bootstrap supplies the native
 * signals on the server thread. Registrations may be added or closed from any thread.
 */
public final class LifecycleBridge implements ServerLifecyclePort, AutoCloseable {
    private final MinecraftServer server;
    private final ArrayList<Registration> readyListeners = new ArrayList<>();
    private final ArrayList<Registration> stoppingListeners = new ArrayList<>();
    private boolean ready;
    private boolean stopping;

    public LifecycleBridge(MinecraftServer server) {
        this.server = Objects.requireNonNull(server, "server");
    }

    public MinecraftServer server() {
        return server;
    }

    @Override
    public synchronized AutoCloseable onReady(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        if (stopping || server.isStopped()) {
            throw new IllegalStateException("Server is stopping");
        }
        if (ready) {
            throw new IllegalStateException("Server is already ready");
        }
        var registration = new Registration(readyListeners, listener);
        readyListeners.add(registration);
        return registration;
    }

    @Override
    public synchronized AutoCloseable onStopping(Runnable listener) {
        Objects.requireNonNull(listener, "listener");
        if (stopping || server.isStopped()) {
            throw new IllegalStateException("Server is stopping");
        }
        var registration = new Registration(stoppingListeners, listener);
        stoppingListeners.add(registration);
        return registration;
    }

    public void signalReady() {
        requirePrimaryThread();
        synchronized (this) {
            if (ready || stopping) {
                return;
            }
            if (server.isStopped()) {
                throw new IllegalStateException("Server has already stopped");
            }
            ready = true;
        }
        dispatch(readyListeners, "ready");
    }

    public void signalStopping() {
        requirePrimaryThread();
        synchronized (this) {
            if (stopping) {
                return;
            }
            stopping = true;
            clear(readyListeners);
        }
        dispatch(stoppingListeners, "stopping");
    }

    /** Supplies stopping as a fallback and releases callbacks even when a listener fails. */
    @Override
    public void close() {
        signalStopping();
    }

    private void requirePrimaryThread() {
        if (!server.isSameThread()) {
            throw new IllegalStateException("Server lifecycle signals require the server thread");
        }
    }

    private void dispatch(ArrayList<Registration> registrations, String signal) {
        ArrayList<Registration> listeners;
        synchronized (this) {
            listeners = new ArrayList<>(registrations);
        }
        IllegalStateException failure = null;
        try {
            for (Registration registration : listeners) {
                Runnable listener;
                synchronized (this) {
                    listener = registration.listener;
                    registration.listener = null;
                }
                if (listener == null) {
                    continue;
                }
                try {
                    listener.run();
                } catch (Throwable cause) {
                    if (failure == null) {
                        failure = new IllegalStateException("Server " + signal + " listener failure");
                    }
                    failure.addSuppressed(cause);
                }
            }
        } finally {
            synchronized (this) {
                clear(registrations);
            }
        }
        if (failure != null) {
            throw failure;
        }
    }

    /** Called with this bridge's monitor held. */
    private void clear(ArrayList<Registration> registrations) {
        for (Registration registration : registrations) {
            registration.listener = null;
        }
        registrations.clear();
    }

    private final class Registration implements AutoCloseable {
        private final ArrayList<Registration> registrations;
        private Runnable listener;

        private Registration(ArrayList<Registration> registrations, Runnable listener) {
            this.registrations = registrations;
            this.listener = listener;
        }

        @Override
        public void close() {
            synchronized (LifecycleBridge.this) {
                listener = null;
                registrations.remove(this);
            }
        }
    }
}
