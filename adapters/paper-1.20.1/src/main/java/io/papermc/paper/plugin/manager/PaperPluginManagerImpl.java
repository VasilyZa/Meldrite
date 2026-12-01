package io.papermc.paper.plugin.manager;

import io.papermc.paper.plugin.PermissionManager;
import io.papermc.paper.plugin.configuration.PluginMeta;
import org.bukkit.Bukkit;
import org.bukkit.Server;
import org.bukkit.command.CommandMap;
import org.bukkit.event.Event;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.HandlerList;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.permissions.Permissible;
import org.bukkit.plugin.EventExecutor;
import org.bukkit.plugin.InvalidDescriptionException;
import org.bukkit.plugin.InvalidPluginException;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginLoader;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.SimplePluginManager;
import org.bukkit.plugin.UnknownDependencyException;

import com.google.common.graph.GraphBuilder;
import com.google.common.graph.MutableGraph;
import dev.meldrite.paper.event.EventDispatcherAdapter;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Paper's 1.20.1 plugin-manager entry point backed by Meldrite's live Bukkit
 * services.  The class intentionally keeps Leaf/Paper's public name and the
 * reflective state shape used by modern plugin tooling while delegating
 * lifecycle and event operations to the profile's authoritative manager.
 */
public final class PaperPluginManagerImpl implements PluginManager, io.papermc.paper.plugin.provider.entrypoint.DependencyContext {
    /** Paper exposes these fields on the manager instance for reflective API access. */
    public final InstanceManager instanceManager;
    public final PaperEventManager paperEventManager;
    public volatile PermissionManager permissionManager;

    private final Server server;
    private final PluginManager delegate;
    private final PermissionStore permissions;
    private Plugin permissionManagerOwner;

    public PaperPluginManagerImpl(Server server, CommandMap commandMap, SimplePluginManager legacyManager) {
        this(server, commandMap, server == null ? null : server.getPluginManager(), legacyManager);
    }

    /** Meldrite constructor: accepts the live profile manager, including its non-Simple implementation. */
    public PaperPluginManagerImpl(Server server, CommandMap commandMap, PluginManager delegate) {
        this(server, commandMap, delegate, new SimplePluginManager(server, null));
    }

    public PaperPluginManagerImpl(Server server, CommandMap commandMap, PluginManager delegate,
                                  SimplePluginManager legacyManager) {
        this.server = java.util.Objects.requireNonNull(server, "server");
        this.delegate = java.util.Objects.requireNonNull(delegate, "delegate");
        this.permissions = new PermissionStore(java.util.Objects.requireNonNull(legacyManager, "legacyManager"));
        this.instanceManager = new InstanceManager();
        this.paperEventManager = new PaperEventManager();
        this.permissionManager = permissions;
        refresh();
    }

    /** Paper plugin manager entry point. */
    public static PaperPluginManagerImpl getInstance() {
        Server current = Bukkit.getServer();
        if (current == null) throw new IllegalStateException("Bukkit server is not bound");
        try {
            Field field = current.getClass().getField("paperPluginManager");
            Object value = field.get(current);
            if (value instanceof PaperPluginManagerImpl manager) return manager;
            throw new IllegalStateException("CraftServer.paperPluginManager has unexpected type: " + value);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("CraftServer.paperPluginManager is unavailable", failure);
        }
    }

    private void refresh() {
        instanceManager.refresh();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.replace(' ', '_').toLowerCase(Locale.ENGLISH);
    }

    @Override public Plugin getPlugin(String name) { return instanceManager.getPlugin(name); }
    @Override public Plugin[] getPlugins() { return instanceManager.getPlugins(); }
    @Override public boolean isPluginEnabled(String name) { Plugin plugin = getPlugin(name); return plugin != null && isPluginEnabled(plugin); }
    @Override public boolean isPluginEnabled(Plugin plugin) {
        return plugin != null && plugin.isEnabled();
    }
    @Override public Plugin loadPlugin(File file) throws InvalidPluginException, InvalidDescriptionException, UnknownDependencyException {
        return delegate.loadPlugin(file);
    }
    @Override public Plugin[] loadPlugins(File directory) { return delegate.loadPlugins(directory); }
    @Override public void disablePlugins() { delegate.disablePlugins(); refresh(); }
    @Override public synchronized void clearPlugins() {
        try { delegate.clearPlugins(); }
        finally {
            // A lifecycle precondition rejection retains the live generation.
            // Completed cleanup still removes registrations when onDisable failed.
            if (delegate.getPlugins().length == 0) {
                permissionManagerOwner = null;
                permissionManager = permissions;
                permissions.clearPermissions();
                paperEventManager.clearEvents();
            }
            refresh();
        }
    }
    @Override public void enablePlugin(Plugin plugin) { delegate.enablePlugin(plugin); refresh(); }
    @Override public void disablePlugin(Plugin plugin) { delegate.disablePlugin(plugin); refresh(); }
    @Override public void callEvent(Event event) {
        try { delegate.callEvent(event); }
        finally {
            if (event instanceof PluginDisableEvent disabled && disabled.getPlugin() == permissionManagerOwner) {
                permissionManagerOwner = null;
                permissionManager = permissions;
            }
        }
    }
    @Override public void registerEvents(Listener listener, Plugin plugin) { delegate.registerEvents(listener, plugin); }
    @Override public void registerEvent(Class<? extends Event> event, Listener listener, EventPriority priority,
                                        EventExecutor executor, Plugin plugin) {
        delegate.registerEvent(event, listener, priority, executor, plugin);
    }
    @Override public void registerEvent(Class<? extends Event> event, Listener listener, EventPriority priority,
                                        EventExecutor executor, Plugin plugin, boolean ignoreCancelled) {
        delegate.registerEvent(event, listener, priority, executor, plugin, ignoreCancelled);
    }
    @Override public void registerInterface(Class<? extends PluginLoader> loader) { delegate.registerInterface(loader); }

    @Override public Permission getPermission(String name) { return permissionManager.getPermission(name); }
    @Override public void addPermission(Permission permission) { permissionManager.addPermission(permission); }
    @Override public void removePermission(Permission permission) { permissionManager.removePermission(permission); }
    @Override public void removePermission(String name) { permissionManager.removePermission(name); }
    @Override public Set<Permission> getDefaultPermissions(boolean op) { return permissionManager.getDefaultPermissions(op); }
    @Override public void recalculatePermissionDefaults(Permission permission) { permissionManager.recalculatePermissionDefaults(permission); }
    @Override public void subscribeToPermission(String permission, Permissible permissible) { permissionManager.subscribeToPermission(permission, permissible); }
    @Override public void unsubscribeFromPermission(String permission, Permissible permissible) { permissionManager.unsubscribeFromPermission(permission, permissible); }
    @Override public Set<Permissible> getPermissionSubscriptions(String permission) { return permissionManager.getPermissionSubscriptions(permission); }
    @Override public void subscribeToDefaultPerms(boolean op, Permissible permissible) { permissionManager.subscribeToDefaultPerms(op, permissible); }
    @Override public void unsubscribeFromDefaultPerms(boolean op, Permissible permissible) { permissionManager.unsubscribeFromDefaultPerms(op, permissible); }
    @Override public Set<Permissible> getDefaultPermSubscriptions(boolean op) { return permissionManager.getDefaultPermSubscriptions(op); }
    @Override public Set<Permission> getPermissions() { return permissionManager.getPermissions(); }
    @Override public void addPermissions(List<Permission> values) { permissionManager.addPermissions(values); }
    @Override public void clearPermissions() { permissionManager.clearPermissions(); }
    @Override public void overridePermissionManager(Plugin plugin, PermissionManager replacement) {
        permissionManagerOwner = replacement == null ? null : java.util.Objects.requireNonNull(plugin, "plugin");
        permissionManager = replacement == null ? permissions : replacement;
    }
    @Override public boolean useTimings() { return false; }

    @Override public boolean isTransitiveDependency(PluginMeta pluginMeta, PluginMeta dependencyConfig) {
        if (pluginMeta == null || dependencyConfig == null) return false;
        String target = dependencyConfig.getName();
        return pluginMeta.getPluginDependencies().stream().anyMatch(target::equalsIgnoreCase)
                || pluginMeta.getPluginSoftDependencies().stream().anyMatch(target::equalsIgnoreCase);
    }
    @Override public boolean hasDependency(String pluginIdentifier) { return getPlugin(pluginIdentifier) != null; }

    /** Paper's provider API exposes this graph for diagnostics and cleanup. */
    public MutableGraph<String> getInstanceManagerGraph() { refresh(); return instanceManager.dependencyGraph; }

    /** Live view matching PaperPluginInstanceManager's reflective field names. */
    public final class InstanceManager {
        public final Map<String, Plugin> lookupNames = new LinkedHashMap<>();
        public final List<Plugin> plugins = new ArrayList<>();
        public volatile MutableGraph<String> dependencyGraph = GraphBuilder.directed().allowsSelfLoops(false).build();

        /** Serializes publication and reads, including callers of the reflective manager API. */
        private synchronized void refresh() {
            Plugin[] current = java.util.Objects.requireNonNull(delegate.getPlugins(), "Plugin manager returned null plugins");
            int index = 0;
            boolean unchanged = true;
            var next = new ArrayList<Plugin>(current.length);
            for (Plugin plugin : current) {
                if (plugin == null) continue;
                if (index >= plugins.size() || plugins.get(index) != plugin) unchanged = false;
                index++;
                next.add(plugin);
            }
            // A status query must not clear the registry or rebuild its dependency graph.
            // Compare identities so a reload replacing same-named plugins is still published.
            if (unchanged && index == plugins.size()) return;
            replacePlugins(next);
        }

        /** Paper's reflective manager contract. */
        public synchronized Plugin getPlugin(String name) {
            refresh();
            return name == null ? null : lookupNames.get(normalize(name));
        }

        public synchronized Plugin[] getPlugins() { refresh(); return plugins.toArray(Plugin[]::new); }

        public boolean isPluginEnabled(String name) {
            return isPluginEnabled(getPlugin(name));
        }

        public synchronized boolean isPluginEnabled(Plugin plugin) {
            return plugin != null && plugins.contains(plugin) && plugin.isEnabled();
        }

        public synchronized void loadPlugin(Plugin plugin) {
            if (plugin == null || plugins.contains(plugin)) return;
            var next = new ArrayList<>(plugins);
            next.add(plugin);
            replacePlugins(next);
        }

        public Plugin loadPlugin(Path path) throws InvalidPluginException, UnknownDependencyException {
            try {
                return PaperPluginManagerImpl.this.loadPlugin(path.toFile());
            } catch (InvalidDescriptionException invalid) {
                throw new InvalidPluginException(invalid);
            }
        }

        public Plugin[] loadPlugins(Path directory) {
            return PaperPluginManagerImpl.this.loadPlugins(directory.toFile());
        }

        public void disablePlugins() { PaperPluginManagerImpl.this.disablePlugins(); }

        // Lifecycle callbacks may wait for other threads which query this manager.
        // Do not retain the registry lock while delegating to the lifecycle owner.
        public void clearPlugins() { PaperPluginManagerImpl.this.clearPlugins(); }

        public void enablePlugin(Plugin plugin) { PaperPluginManagerImpl.this.enablePlugin(plugin); }

        public void disablePlugin(Plugin plugin) { PaperPluginManagerImpl.this.disablePlugin(plugin); }

        public boolean isTransitiveDepend(PluginMeta plugin, PluginMeta depend) {
            return PaperPluginManagerImpl.this.isTransitiveDependency(plugin, depend);
        }

        public boolean hasDependency(String pluginIdentifier) {
            return PaperPluginManagerImpl.this.hasDependency(pluginIdentifier);
        }

        public MutableGraph<String> getDependencyGraph() { refresh(); return dependencyGraph; }

        /** Called under this manager's lock; failed metadata reads leave the old state intact. */
        private void replacePlugins(List<Plugin> current) {
            var names = new LinkedHashMap<String, Plugin>();
            MutableGraph<String> graph = GraphBuilder.directed().allowsSelfLoops(false).build();
            for (Plugin plugin : current) {
                names.put(normalize(plugin.getName()), plugin);
                String name = plugin.getName(); graph.addNode(name);
                var description = plugin.getDescription();
                if (description == null) continue;
                if (description.getProvides() != null) for (String provided : description.getProvides()) {
                    names.putIfAbsent(normalize(provided), plugin);
                }
                for (String dependency : description.getDepend()) {
                    graph.putEdge(dependency, name);
                }
            }
            plugins.clear();
            plugins.addAll(current);
            lookupNames.clear();
            lookupNames.putAll(names);
            dependencyGraph = graph;
        }
    }

    /** Adapter exposed under Paper's field name for BukkitPluginLoader/reflective callers. */
    public final class PaperEventManager {
        public Map<Class<? extends Event>, Set<org.bukkit.plugin.RegisteredListener>> createRegisteredListeners(
                Listener listener, Plugin plugin) {
            return EventDispatcherAdapter.createRegisteredListeners(listener, plugin);
        }
        public void registerEvents(Listener listener, Plugin plugin) { delegate.registerEvents(listener, plugin); }
        public void registerEvent(Class<? extends Event> event, Listener listener, EventPriority priority,
                                   EventExecutor executor, Plugin plugin, boolean ignoreCancelled) {
            delegate.registerEvent(event, listener, priority, executor, plugin, ignoreCancelled);
        }
        public void callEvent(Event event) { PaperPluginManagerImpl.this.callEvent(event); }
        public void clearEvents() { HandlerList.unregisterAll(); }
    }

    private static final class PermissionStore implements PermissionManager {
        private final SimplePluginManager legacyManager;

        private PermissionStore(SimplePluginManager legacyManager) { this.legacyManager = legacyManager; }

        // Plugins such as LuckPerms replace these public maps. Read the live fields
        // on every operation so reflective injection and Bukkit use one authority.
        @Override public Permission getPermission(String name) { return name == null ? null : legacyManager.permissions.get(name.toLowerCase(Locale.ROOT)); }
        @Override public void addPermission(Permission permission) {
            if (permission == null) throw new IllegalArgumentException("permission");
            String name = permission.getName().toLowerCase(Locale.ROOT);
            if (legacyManager.permissions.putIfAbsent(name, permission) != null) throw new IllegalArgumentException("Permission " + name + " is already defined");
            updateDefaults(permission);
            refreshPermissibles(name);
        }
        @Override public void removePermission(Permission permission) { if (permission != null) removePermission(permission.getName()); }
        @Override public void removePermission(String name) {
            if (name == null) return;
            String key = name.toLowerCase(Locale.ROOT);
            Permission removed = legacyManager.permissions.remove(key);
            if (removed == null) return;
            legacyManager.defaultPerms.values().forEach(values -> values.remove(removed));
            refreshPermissibles(key);
        }
        @Override public Set<Permission> getDefaultPermissions(boolean op) { return Collections.unmodifiableSet(new LinkedHashSet<>(legacyManager.defaultPerms.get(op))); }
        @Override public void recalculatePermissionDefaults(Permission permission) {
            if (permission != null && getPermission(permission.getName()) == permission) {
                updateDefaults(permission);
                refreshPermissibles(permission.getName());
            }
        }
        private void updateDefaults(Permission permission) {
            for (boolean op : new boolean[]{false, true}) {
                Set<Permission> values = legacyManager.defaultPerms.get(op);
                if (permission.getDefault().getValue(op)) values.add(permission);
                else values.remove(permission);
            }
        }
        private void refreshPermissibles(String name) {
            Set<Permissible> affected = new LinkedHashSet<>(getPermissionSubscriptions(name));
            affected.addAll(getDefaultPermSubscriptions(false));
            affected.addAll(getDefaultPermSubscriptions(true));
            affected.forEach(Permissible::recalculatePermissions);
        }
        @Override public void subscribeToPermission(String permission, Permissible permissible) {
            if (permission != null && permissible != null) legacyManager.permSubs
                    .computeIfAbsent(permission.toLowerCase(Locale.ROOT), key -> new WeakHashMap<>()).put(permissible, true);
        }
        @Override public void unsubscribeFromPermission(String permission, Permissible permissible) {
            Map<Permissible, Boolean> values = permission == null ? null : legacyManager.permSubs.get(permission.toLowerCase(Locale.ROOT));
            if (values != null) values.remove(permissible);
        }
        @Override public Set<Permissible> getPermissionSubscriptions(String permission) {
            Map<Permissible, Boolean> values = permission == null ? null : legacyManager.permSubs.get(permission.toLowerCase(Locale.ROOT));
            return values == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(values.keySet()));
        }
        @Override public void subscribeToDefaultPerms(boolean op, Permissible permissible) {
            if (permissible != null) legacyManager.defSubs.computeIfAbsent(op, key -> new WeakHashMap<>()).put(permissible, true);
        }
        @Override public void unsubscribeFromDefaultPerms(boolean op, Permissible permissible) {
            Map<Permissible, Boolean> values = legacyManager.defSubs.get(op);
            if (values != null) values.remove(permissible);
        }
        @Override public Set<Permissible> getDefaultPermSubscriptions(boolean op) {
            Map<Permissible, Boolean> values = legacyManager.defSubs.get(op);
            return values == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(values.keySet()));
        }
        @Override public Set<Permission> getPermissions() { return Collections.unmodifiableSet(new LinkedHashSet<>(legacyManager.permissions.values())); }
        @Override public void addPermissions(List<Permission> values) { if (values != null) values.forEach(this::addPermission); }
        @Override public void clearPermissions() {
            legacyManager.permissions.clear();
            legacyManager.defaultPerms.values().forEach(Set::clear);
            legacyManager.permSubs.clear();
            legacyManager.defSubs.clear();
        }
    }
}
