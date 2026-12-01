package dev.meldrite.v1201.bridge;

import dev.meldrite.bridge.RegistryPort;
import dev.meldrite.foundation.RegistryEpoch;
import dev.meldrite.foundation.ResourceKey;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Scoped native key projection for the 1.20.1 composition.
 *
 * Each publication contains every scope and its key-inventory epoch. Native
 * reload integration supplies a fresh sample after successful resource apply.
 * Tags, entry payloads and recipe managers have independent native lifetimes.
 */
public final class RegistryBridge implements RegistryPort {
    public record ScopeSnapshot(RegistryEpoch epoch, Set<ResourceKey> entries) {
        public ScopeSnapshot {
            Objects.requireNonNull(epoch, "epoch");
            entries = Set.copyOf(entries);
        }
    }

    private record State(Map<String, ScopeSnapshot> snapshots, Set<String> staticScopes,
                         Set<String> reloadableScopes) {
        private State {
            snapshots = Map.copyOf(snapshots);
            staticScopes = Set.copyOf(staticScopes);
            reloadableScopes = Set.copyOf(reloadableScopes);
        }
    }

    public static final class Prepared {
        private final RegistryBridge owner;
        private final State base;
        private final State replacement;
        private final Set<ResourceKey> notifications;

        private Prepared(RegistryBridge owner, State base, State replacement, Set<ResourceKey> notifications) {
            this.owner = owner;
            this.base = base;
            this.replacement = replacement;
            this.notifications = Set.copyOf(notifications);
        }
    }

    private final Thread primaryThread = Thread.currentThread();
    private final Set<Consumer<ResourceKey>> listeners = new LinkedHashSet<>();
    private volatile State state;
    private boolean notifying;

    public RegistryBridge(Map<String, ? extends Set<ResourceKey>> initial) {
        this(initial, staticScopes(initial), initial.containsKey("reloadable") ? Set.of("reloadable") : Set.of());
    }

    public RegistryBridge(NativeRegistrySnapshot initial) {
        this(initial.scopes(), initial.staticScopes(), initial.reloadableScopes());
    }

    private RegistryBridge(Map<String, ? extends Set<ResourceKey>> initial,
                           Set<String> staticScopes, Set<String> reloadableScopes) {
        Objects.requireNonNull(initial, "initial");
        Map<String, ScopeSnapshot> snapshots = new LinkedHashMap<>();
        initial.forEach((scope, values) -> snapshots.put(requireScope(scope),
                new ScopeSnapshot(new RegistryEpoch(scope, 1), values)));
        state = new State(snapshots, staticScopes, reloadableScopes);
    }

    /** Preserves the existing notification of every entry in the replacement set. */
    public void replaceReloadable(Set<ResourceKey> values) {
        Set<ResourceKey> next = Set.copyOf(values);
        State base = state;
        Map<String, Set<ResourceKey>> scopes = new LinkedHashMap<>();
        base.snapshots().forEach((scope, snapshot) -> scopes.put(scope, snapshot.entries()));
        Set<String> reloadableScopes = new LinkedHashSet<>(base.reloadableScopes());
        reloadableScopes.add("reloadable");
        Map<String, Set<ResourceKey>> named = new LinkedHashMap<>();
        for (ResourceKey key : next) {
            String scope = key.registryNamespace() + ":" + key.registryPath();
            named.computeIfAbsent(scope, ignored -> new LinkedHashSet<>()).add(key);
        }
        base.reloadableScopes().forEach(scope -> scopes.put(scope, named.getOrDefault(scope, Set.of())));
        scopes.put("reloadable", next);
        commitReload(prepare(base, scopes, base.staticScopes(), reloadableScopes, next));
    }

    /** Stages every scope together. Changed and removed keys are invalidated after publication. */
    public Prepared prepareReload(NativeRegistrySnapshot replacement) {
        Objects.requireNonNull(replacement, "replacement");
        return prepare(state, replacement.scopes(), replacement.staticScopes(), replacement.reloadableScopes(), null);
    }

    private Prepared prepare(State base, Map<String, Set<ResourceKey>> scopes,
                             Set<String> staticScopes, Set<String> reloadableScopes,
                             Set<ResourceKey> notifications) {
        if (!base.staticScopes().equals(staticScopes)) {
            throw new IllegalArgumentException("STATIC_REGISTRY_FROZEN");
        }
        for (String scope : staticScopes) {
            if (!base.snapshots().get(scope).entries().equals(scopes.get(scope))) {
                throw new IllegalArgumentException("STATIC_REGISTRY_FROZEN " + scope);
            }
        }
        Map<String, Set<ResourceKey>> complete = new LinkedHashMap<>(scopes);
        base.snapshots().keySet().forEach(scope -> complete.putIfAbsent(scope, Set.of()));
        Set<String> managed = new LinkedHashSet<>(reloadableScopes);
        managed.addAll(base.reloadableScopes());
        Map<String, ScopeSnapshot> snapshots = new LinkedHashMap<>();
        Set<ResourceKey> changed = new LinkedHashSet<>();
        complete.forEach((scope, values) -> {
            ScopeSnapshot previous = base.snapshots().get(scope);
            if (previous != null && scopes.containsKey(scope)
                    && base.reloadableScopes().contains(scope) != reloadableScopes.contains(scope)) {
                throw new IllegalArgumentException("REGISTRY_LIFECYCLE_CHANGED " + scope);
            }
            boolean same = previous != null && previous.entries().equals(values);
            long revision = previous == null ? 0 : previous.epoch().revision();
            if (!same) revision = Math.addExact(revision, 1);
            snapshots.put(scope, new ScopeSnapshot(new RegistryEpoch(scope, revision), values));
            if (!same) {
                if (previous != null) changed.addAll(previous.entries());
                changed.addAll(values);
            }
        });
        return new Prepared(this, base, new State(snapshots, staticScopes, managed),
                notifications == null ? changed : notifications);
    }

    /** Commits on the construction thread, then invokes the captured listeners outside the monitor. */
    public void commitReload(Prepared prepared) {
        Objects.requireNonNull(prepared, "prepared");
        if (Thread.currentThread() != primaryThread) throw new IllegalStateException("ASYNC_REGISTRY_COMMIT");
        List<Consumer<ResourceKey>> observers;
        synchronized (this) {
            if (prepared.owner != this) throw new IllegalArgumentException("Foreign preparation");
            if (state != prepared.base) throw new IllegalStateException("STALE_RELOAD_PREPARATION");
            if (notifying) throw new IllegalStateException("REENTRANT_REGISTRY_COMMIT");
            observers = List.copyOf(listeners);
            state = prepared.replacement;
            notifying = true;
        }
        RuntimeException notificationFailure = null;
        try {
            for (ResourceKey key : prepared.notifications) {
                for (Consumer<ResourceKey> observer : observers) {
                    try {
                        observer.accept(key);
                    } catch (RuntimeException failure) {
                        if (notificationFailure == null) {
                            notificationFailure = new IllegalStateException("REGISTRY_LISTENER_FAILED_AFTER_COMMIT");
                        }
                        notificationFailure.addSuppressed(failure);
                    }
                }
            }
        } finally {
            synchronized (this) { notifying = false; }
        }
        if (notificationFailure != null) throw notificationFailure;
    }

    @Override public Optional<ResourceKey> resolve(ResourceKey key, RegistryEpoch epoch) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(epoch, "epoch");
        ScopeSnapshot snapshot = state.snapshots().get(epoch.scope());
        if (snapshot == null || !snapshot.epoch().equals(epoch)) return Optional.empty();
        return snapshot.entries().contains(key) ? Optional.of(key) : Optional.empty();
    }

    @Override public Set<ResourceKey> snapshot(String scope) {
        ScopeSnapshot snapshot = state.snapshots().get(requireScope(scope));
        return snapshot == null ? Set.of() : snapshot.entries();
    }

    /** Removed dynamic scopes retain an empty snapshot and their last epoch. */
    public Optional<RegistryEpoch> epoch(String scope) {
        ScopeSnapshot snapshot = state.snapshots().get(requireScope(scope));
        return snapshot == null ? Optional.empty() : Optional.of(snapshot.epoch());
    }

    /** Captures keys and epochs from one immutable publication. */
    public Map<String, ScopeSnapshot> snapshots() {
        return state.snapshots();
    }

    @Override public synchronized AutoCloseable lifecycle(Consumer<ResourceKey> listener) {
        listeners.add(Objects.requireNonNull(listener, "listener"));
        return () -> { synchronized (RegistryBridge.this) { listeners.remove(listener); } };
    }

    public Set<String> scopes() { return state.snapshots().keySet(); }

    private static Set<String> staticScopes(Map<String, ? extends Set<ResourceKey>> initial) {
        Set<String> scopes = new LinkedHashSet<>(Objects.requireNonNull(initial, "initial").keySet());
        scopes.remove("reloadable");
        return Set.copyOf(scopes);
    }

    private static String requireScope(String scope) {
        Objects.requireNonNull(scope, "scope");
        if (scope.isBlank()) throw new IllegalArgumentException("scope must not be blank");
        return scope;
    }
}
