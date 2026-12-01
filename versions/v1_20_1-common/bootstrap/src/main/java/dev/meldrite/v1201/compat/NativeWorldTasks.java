package dev.meldrite.v1201.compat;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** Owns native POI and structure callbacks queued on the server by one world. */
public final class NativeWorldTasks {
    private final Set<Task> pending = new LinkedHashSet<>();
    private boolean closed;

    public synchronized Task register(Runnable action) {
        Objects.requireNonNull(action);
        if (closed) return null;
        Task task = new Task(action);
        pending.add(task);
        return task;
    }

    /** Called on the server thread before persisting the world. */
    public void drain() {
        Task task;
        while ((task = next()) != null) task.run();
    }

    private synchronized Task next() {
        return pending.isEmpty() ? null : pending.iterator().next();
    }

    /** Stops new callbacks before closing I/O, retaining the requested save/discard semantics. */
    public void close(boolean discard) {
        synchronized (this) { closed = true; }
        try {
            if (!discard) drain();
        } finally {
            synchronized (this) {
                for (Task task : pending) task.action = null;
                pending.clear();
            }
        }
    }

    public final class Task implements Runnable {
        private Runnable action;

        private Task(Runnable action) { this.action = action; }

        @Override
        public void run() {
            Runnable claimed;
            synchronized (NativeWorldTasks.this) {
                claimed = action;
                action = null;
                pending.remove(this);
            }
            // The server queue may retain this wrapper after a save or world unload consumed it.
            if (claimed != null) claimed.run();
        }

        public void cancel() {
            synchronized (NativeWorldTasks.this) {
                action = null;
                pending.remove(this);
            }
        }
    }
}
