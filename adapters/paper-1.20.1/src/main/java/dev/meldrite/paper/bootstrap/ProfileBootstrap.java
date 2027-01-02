package dev.meldrite.paper.bootstrap;

import dev.meldrite.bridge.*;
import dev.meldrite.paper.*;
import dev.meldrite.paper.event.EventDispatcherAdapter;
import dev.meldrite.paper.event.EventFactory;
import dev.meldrite.paper.facade.*;
import dev.meldrite.paper.generated.org.bukkit.plugin.ServicesManagerAdapter;
import dev.meldrite.paper.scheduler.SchedulerAdapter;
import dev.meldrite.paper.scheduler.PaperSchedulerAdapter;
import dev.meldrite.paper.compat.LegacyPluginRemapping;
import dev.meldrite.paper.compat.PluginRemapping;
import dev.meldrite.paper.compat.WorldSpawnAbiTransform;
import dev.meldrite.paper.compat.WorldEditRegistryTransform;
import dev.meldrite.plugin.classloading.*;
import dev.meldrite.plugin.runtime.*;
import dev.meldrite.plugin.spi.*;
import dev.meldrite.scheduler.*;
import dev.meldrite.service.*;
import dev.meldrite.event.EventPolicy;
import dev.meldrite.event.ActionToken;
import dev.meldrite.event.EventCoordinator;
import dev.meldrite.adventure.ComponentCodec;
import dev.meldrite.registry.ProjectionResult;
import java.nio.file.*;
import java.time.Duration;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.*;
import org.bukkit.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginManager;
import org.bukkit.command.CommandMap;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.SimpleCommandMap;

/** Profile-owned API projections around the existing shared services and lifecycle algorithms. */
public final class ProfileBootstrap implements AutoCloseable {
    private final ExecutionPort execution;
    private final WorldPort worldPort;
    private final EntityPort entityPort;
    private final WorldService worlds;
    private final EntityService entities;
    private final ArrayDeque<AutoCloseable> owned = new ArrayDeque<>();
    private final AtomicInteger remaps = new AtomicInteger();
    private final PluginLoaderEngine engine;
    private final FacadeContext facade;
    private final Path pluginsDirectory;
    private final TickScheduler ticks;
    private final AsyncScheduler async;
    private final SchedulerAdapter scheduler;
    private final PaperSchedulerAdapter paperScheduler;
    private final ItemFactoryAdapter itemFactory;
    private final ServicesManagerAdapter services;
    private final EventDispatcherAdapter events;
    private final EventCoordinator eventCoordinator;
    private final EventFactory eventFactory;
    private volatile PluginManager pluginManager;
    private final CommandMap commandMap;
    private final PluginRemapping remapping;
    private final Set<Plugin> commandsRegistered = Collections.newSetFromMap(new IdentityHashMap<>());
    private final ComponentCodec components = new ComponentCodec();
    private volatile List<PluginHostAdapter> hosts = List.of();
    private LoadPlan plan;
    private PaperProviderAdapter provider;
    private PluginController controller;
    private boolean closed;
    private boolean serverLoaded;
    private boolean reloading;

    public static ProfileBootstrap create(BridgeBundle bridges, Path directory) throws Exception {
        return create(bridges, directory, List.of());
    }
    public static ProfileBootstrap create(BridgeBundle bridges, Path directory, List<NativeRoute> nativeRoutes) throws Exception {
        return create(bridges, directory, nativeRoutes, ProfileServer::new);
    }
    public static ProfileBootstrap create(BridgeBundle bridges, Path directory, List<NativeRoute> nativeRoutes,
            java.util.function.BiFunction<FacadeContext, ProfileBootstrap, org.bukkit.Server> serverCreator) throws Exception {
        return create(bridges, directory, nativeRoutes, serverCreator, null);
    }
    public static ProfileBootstrap create(BridgeBundle bridges, Path directory, List<NativeRoute> nativeRoutes,
            java.util.function.BiFunction<FacadeContext, ProfileBootstrap, org.bukkit.Server> serverCreator,
            dev.meldrite.plugin.spi.GlobalLibraryAccess globalLibraries) throws Exception {
        return create(bridges, directory, nativeRoutes, serverCreator, globalLibraries, new LegacyPluginRemapping());
    }
    public static ProfileBootstrap create(BridgeBundle bridges, Path directory, List<NativeRoute> nativeRoutes,
            java.util.function.BiFunction<FacadeContext, ProfileBootstrap, org.bukkit.Server> serverCreator,
            dev.meldrite.plugin.spi.GlobalLibraryAccess globalLibraries, PluginRemapping remapping) throws Exception {
        return new ProfileBootstrap(bridges, directory, nativeRoutes, serverCreator, globalLibraries, remapping);
    }
    public FacadeContext facadeContext() { primary(); return facade; }
    private ProfileBootstrap(BridgeBundle bridges, Path directory, List<NativeRoute> nativeRoutes,
            java.util.function.BiFunction<FacadeContext, ProfileBootstrap, org.bukkit.Server> serverCreator,
            dev.meldrite.plugin.spi.GlobalLibraryAccess globalLibraries, PluginRemapping remapping) throws Exception {
        execution = bridges.execution().orElseThrow(() -> new IllegalStateException("MISSING_REQUIRED_CAPABILITY: execution"));
        primary();
        if (globalLibraries != null) own(globalLibraries);
        try {
            this.remapping = java.util.Objects.requireNonNull(remapping);
            pluginsDirectory = Files.createDirectories(directory.resolve("plugins"));
            ClassLoader apiLoader = globalLibraries == null ? getClass().getClassLoader() : globalLibraries.sourceLoader();
            var authority = new ApiAuthority(apiLoader, ApiProviderLocator.paths(apiLoader));
            ClassTransform transformer = new ClassTransform() {
                    @Override public void prepareLibrary(Path source, TransformContext context) throws Exception {
                        remapping.prepareLibrary(source, context);
                    }
                    @Override public byte[] prepare(byte[] bytes, TransformContext context) throws Exception {
                        byte[] compatible = new WorldSpawnAbiTransform().apply(bytes, context);
                        compatible = new WorldEditRegistryTransform().apply(compatible, context);
                        return remapping.prepare(compatible, context);
                    }
                    @Override public byte[] apply(byte[] bytes, TransformContext context) throws Exception {
                        remaps.incrementAndGet();
                        return remapping.apply(bytes, context);
                    }
                };
            engine = globalLibraries == null ? new PluginLoaderEngine(authority, transformer, nativeRoutes)
                    : new PluginLoaderEngine(authority, transformer, nativeRoutes, globalLibraries, directory.resolve("cache/meldrite/global-libraries"));
            // The engine takes ownership only after its constructor succeeds.
            if (globalLibraries != null) owned.pop();
            own(engine);
            // Absent game effects reject explicitly. V1 installs only the proven lifecycle/execution bridges.
            worldPort = bridges.world().orElse(world -> { throw new UnsupportedOperationException("UNSUPPORTED_CAPABILITY: world.lifecycle"); });
            entityPort = bridges.entity().orElse(entity -> { throw new UnsupportedOperationException("UNSUPPORTED_CAPABILITY: entity.lifecycle"); });
            worlds = new WorldService(worldPort, execution);
            entities = new EntityService(entityPort, worlds);
            facade = own(new FacadeContext(entities, worlds, execution,
                new FacadeContext.ServerInfo("Paper", "git-Paper-196 (MC: 1.20.1)", "1.20.1-R0.1-SNAPSHOT", "1.20.1", pluginsDirectory,
                            Logger.getLogger("Meldrite")), context -> serverCreator.apply(context, this)));
            bridges.networkAudience().ifPresent(network -> facade.installAudiences(network, components));
            // Version servers can own a concrete Craft command map for their reflective ABI.
            // Registration, lookup and dispatch must all use that authoritative instance.
            var serverCommands = facade.server().getCommandMap();
            commandMap = serverCommands == null ? new SimpleCommandMap(facade.server()) : serverCommands;
            events = new EventDispatcherAdapter(new EventPolicy(execution, 32),
                    failure -> Logger.getLogger("Meldrite.Events").log(Level.SEVERE, "Plugin listener failed", failure.cause()), engine);
            eventCoordinator = new EventCoordinator(new EventPolicy(execution, 16),
                    failure -> Logger.getLogger("Meldrite.Events").log(Level.SEVERE, "Native action failed", failure));
            eventFactory = new EventFactory(this::playerProjection,
                    point -> {
                        try { return new ProjectionResult.Exact<>(facade.block(point)); }
                        catch (RuntimeException failure) { return new ProjectionResult.Unavailable<>(failure.getMessage()); }
                    }, new dev.meldrite.paper.registry.MaterialProjection());
            services = own(new ServicesManagerAdapter(execution, this::scope, events::callEvent));
            // Close the tick scheduler before the async executor.  PluginScope
            // cancellation removes pending handles first; otherwise the
            // executor drains stale queued callbacks during server shutdown.
            var workers = WorkerSettings.system();
            dev.meldrite.paper.map.VectorMapColors.configureWorkers(workers);
            own((AutoCloseable) dev.meldrite.paper.map.VectorMapColors::closeWorkers);
            async = own(AsyncScheduler.configured(Duration.ofSeconds(10)));
            Logger.getLogger("Meldrite.Workers").info("Background workers: CPUs=" + workers.processors()
                    + ", async=" + workers.asyncThreads() + ", async queue=" + workers.asyncQueueCapacity()
                    + ", compute lanes=" + workers.computeThreads());
            ticks = own(new TickScheduler(execution, execution.currentTick(),
                    failure -> Logger.getLogger("Meldrite.Scheduler").log(Level.SEVERE, "Plugin task failed", failure.cause())));
            scheduler = new SchedulerAdapter(ticks, async, this::scope, engine);
            paperScheduler = new PaperSchedulerAdapter(scheduler);
            facade.installEntitySchedulers(own(new dev.meldrite.paper.scheduler.EntitySchedulerService(execution, this::scope, engine)));
            itemFactory = org.bukkit.craftbukkit.inventory.CraftItemFactory.instance();
            own(new ConfigurationService(directory.resolve("plugin-data")));
            own(new PersistentDataService());
            if (Bukkit.getServer() != null) throw new IllegalStateException("API_SERVER_ALREADY_BOUND");
            Bukkit.setServer(facade.server());
            org.spigotmc.SpigotConfig.init(directory.resolve("spigot.yml").toFile());
            if (components.fromJson(components.json(net.kyori.adventure.text.Component.text("Meldrite"))) == null) {
                throw new IllegalStateException("ADVENTURE_CODEC_UNAVAILABLE");
            }
            own(() -> shutdownPlugins(true));
        } catch (Throwable failure) {
            try { close(); } catch (Throwable cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            throw failure;
        }
    }
    private <T extends AutoCloseable> T own(T resource) { owned.push(resource); return resource; }
    private void primary() { if (!execution.isPrimaryThread()) throw new IllegalStateException("PROFILE_BOOTSTRAP_OFF_PRIMARY"); }
    private PluginScope scope(Plugin plugin) {
        for (var host : hosts) if (host.loader().getPlugin() == plugin) return host.scope();
        throw new IllegalArgumentException("UNKNOWN_PLUGIN_OWNER: " + plugin.getName());
    }
    private Plugin plugin(String name) {
        for (var host : hosts) if (host.identity().id().equals(name) || host.loader().getPlugin() != null
                && host.loader().getPlugin().getName().equals(name)) return host.loader().getPlugin();
        throw new IllegalArgumentException("UNKNOWN_PLUGIN_OWNER: " + name);
    }
    public void discover() throws Exception {
        primary();
        if (closed) throw new IllegalStateException("PROFILE_CLOSED");
        if (controller != null) throw new IllegalStateException("PLUGINS_ALREADY_DISCOVERED");
        var descriptor = new DescriptorAdapter();
        var logger = Logger.getLogger("Meldrite.Plugins");
        var discovered = new PluginDiscovery(descriptor).discover(pluginsDirectory,
                (jar, failure) -> logger.log(Level.SEVERE, "Plugin rejected: " + jar.getFileName() + ": " + failure.getMessage(), failure));
        plan = new DependencyPlanner().planAvailable(discovered.stream().map(PluginDiscovery.DiscoveredPlugin::descriptor).toList(), descriptor.dependencyRules());
        for (var diagnostic : plan.diagnostics()) {
            logger.warning(diagnostic.code() + ": " + diagnostic.stage() + " " + diagnostic.message());
        }
        Set<String> available = new HashSet<>(plan.serverOrder());
        discovered = discovered.stream().filter(found -> available.contains(found.descriptor().identity().id())).toList();
        provider = new PaperProviderAdapter(engine, facade.server(), pluginsDirectory,
                new LibraryResolver(pluginsDirectory.resolve(".libraries"), List.of(), List.of(), true, true), remapping);
        hosts = provider.prepare(discovered, plan);
        controller = new PluginController(plan, new ArrayList<PluginHost>(hosts), Set.of(PluginController.Step.ENABLE));
    }
    private void shutdownPlugins(boolean unload) {
        if (controller == null) return;
        if (unload) controller.close();
        else controller.disableAll();
        var failures = controller.diagnostics().stream().filter(diagnostic -> diagnostic.code().equals("PLUGIN_DISABLE_FAILED")
                || diagnostic.code().equals("PLUGIN_CLEANUP_FAILED")).toList();
        if (!failures.isEmpty()) {
            var failure = new IllegalStateException("PLUGIN_SHUTDOWN_FAILED: " + failures);
            for (var diagnostic : failures) {
                Logger.getLogger("Meldrite.Plugins").log(Level.SEVERE, diagnostic.message(), diagnostic.cause());
                if (diagnostic.cause() != null) failure.addSuppressed(diagnostic.cause());
            }
            throw failure;
        }
    }
    private void clearPluginHosts() {
        primary();
        if (controller != null) controller.checkIdle();
        try { shutdownPlugins(true); }
        finally {
            hosts = List.of();
            plan = null;
            provider = null;
            controller = null;
            commandsRegistered.clear();
            org.bukkit.event.HandlerList.unregisterAll();
        }
    }
    private void reload(Runnable validateReload, Runnable clearPluginState, Runnable reloadResources, Runnable publishCommands) {
        primary();
        if (closed || ((ServerAdapter) facade.server()).isStopping()) throw new IllegalStateException("PROFILE_STOPPING");
        if (!serverLoaded) throw new IllegalStateException("RELOAD_BEFORE_WORLDS_READY");
        if (reloading) throw new IllegalStateException("PLUGIN_RELOAD_REENTRANT");
        if (controller != null) controller.checkIdle();
        validateReload.run();
        var manager = facade.server().getPluginManager();
        reloading = true;
        boolean pluginsChanged = false;
        long reloadStarted = System.nanoTime();
        try {
            var configuration = dev.meldrite.paper.configuration.ServerConfiguration.current();
            reloadStage("configuration", () -> {
                configuration.reload();
                org.spigotmc.SpigotConfig.refreshFromDiskSnapshot(configuration);
            });
            pluginsChanged = true;
            reloadStage("retire class loaders", engine::prepareReload);
            reloadStage("disable and clear plugins", manager::clearPlugins);
            reloadStage("clear commands and plugin state", () -> {
                commandMap.clearCommands();
                clearPluginState.run();
            });
            reloadStage("server resources", reloadResources::run);
            if (manager instanceof io.papermc.paper.plugin.manager.PaperPluginManagerImpl
                    || manager instanceof org.bukkit.plugin.SimplePluginManager) {
                org.bukkit.util.permissions.DefaultPermissions.registerCorePermissions();
            }
            reloadStage("discover and prepare plugins", this::discover);
            reloadStage("bootstrap plugins", this::bootstrapPlugins);
            reloadStage("load plugins", this::loadPlugins);
            reloadStage("enable STARTUP plugins", () -> enable(PluginDescriptor.EnablePhase.STARTUP));
            reloadStage("enable POSTWORLD plugins", () -> enable(PluginDescriptor.EnablePhase.POSTWORLD));
            reloadStage("publish commands and permissions", publishCommands::run);
            reloadStage("ServerLoadEvent", () -> events.callEvent(new org.bukkit.event.server.ServerLoadEvent(org.bukkit.event.server.ServerLoadEvent.LoadType.RELOAD)));
            Logger.getLogger("Meldrite.Reload").info("Plugin reload completed in " + elapsedMillis(reloadStarted) + " ms");
        } catch (Exception | Error failure) {
            if (pluginsChanged) {
                cleanupAfterReloadFailure(failure, manager::clearPlugins);
                cleanupAfterReloadFailure(failure, commandMap::clearCommands);
                cleanupAfterReloadFailure(failure, clearPluginState);
                cleanupAfterReloadFailure(failure, publishCommands);
            }
            Logger.getLogger("Meldrite.Plugins").log(Level.SEVERE, "Bukkit plugin reload failed", failure);
            if (failure instanceof Error error) throw error;
            throw new IllegalStateException("PLUGIN_RELOAD_FAILED", failure);
        } finally { reloading = false; }
    }
    @FunctionalInterface private interface ReloadStep { void run() throws Exception; }
    private static void reloadStage(String name, ReloadStep step) throws Exception {
        var logger = Logger.getLogger("Meldrite.Reload");
        logger.info("Reload stage started: " + name);
        long started = System.nanoTime();
        try { step.run(); }
        catch (Exception | Error failure) {
            logger.warning("Reload stage failed: " + name + " after " + elapsedMillis(started) + " ms");
            throw failure;
        }
        long elapsed = elapsedMillis(started);
        logger.log(elapsed >= 1000 ? Level.WARNING : Level.INFO,
                "Reload stage completed: " + name + " in " + elapsed + " ms");
    }
    private static long elapsedMillis(long started) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
    }
    private static void cleanupAfterReloadFailure(Throwable original, Runnable operation) {
        try { operation.run(); }
        catch (Throwable cleanup) { if (cleanup != original) original.addSuppressed(cleanup); }
    }
    public void bootstrapPlugins() throws Exception { primary(); provider.bootstrap(hosts, plan); }
    public void loadPlugins() { primary(); controller.loadAll(); reportFailures(); }
    public void enableStartup() { enable(PluginDescriptor.EnablePhase.STARTUP); }
    public void worldsReady() {
        primary();
        if (serverLoaded) return;
        bindLoadedWorlds();
        facade.markWorldsReady();
        enable(PluginDescriptor.EnablePhase.POSTWORLD);
        serverLoaded = true;
        events.callEvent(new org.bukkit.event.server.ServerLoadEvent(org.bukkit.event.server.ServerLoadEvent.LoadType.STARTUP));
    }

    /** Installs the profile-owned event construction and dispatch path behind the version gateway. */
    public EventIngressPort eventIngress() {
        return action -> {
            primary();
            try (var token = new ActionToken(action.token())) {
                return eventCoordinator.dispatch(token, action, false, eventFactory::create,
                        events::callEvent, eventFactory::decision);
            }
        };
    }

    private ProjectionResult<org.bukkit.entity.Player> playerProjection(dev.meldrite.foundation.EntityHandle handle) {
        try {
            var info = entityPort.describe(handle).orElse(null);
            if (info == null || !info.player()) return new ProjectionResult.Unavailable<>("player absent");
            var reference = worlds.reference(handle.world());
            var identity = new EntityService.Identity(handle, reference, 0, true, info.name());
            var entity = facade.entity(identity);
            if (!(entity instanceof org.bukkit.entity.Player player)) return new ProjectionResult.Unavailable<>("not a player");
            return new ProjectionResult.Exact<>(player);
        } catch (RuntimeException failure) {
            return new ProjectionResult.Unavailable<>(failure.getMessage());
        }
    }

    private void bindLoadedWorlds() {
        for (var info : worldPort.loadedWorlds()) {
            try { worlds.reference(info.key()); }
            catch (IllegalStateException absent) { worlds.bind(info.key(), info.uid(), info.name()); }
        }
    }
    /** Registers a native level already published by the version lifecycle. */
    public org.bukkit.World bindWorld(dev.meldrite.foundation.WorldKey key, java.util.UUID uid, String name) {
        primary();
        var reference = worlds.bind(key, uid, name);
        try { return facade.world(reference); }
        catch (RuntimeException | Error failure) {
            try { facade.unload(reference); }
            catch (RuntimeException | Error cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            try { worlds.unbind(reference); }
            catch (RuntimeException | Error cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    /** Invalidates wrappers before a dimension key can be reused by another native level. */
    public void unbindWorld(dev.meldrite.foundation.WorldKey key) {
        primary();
        var reference = worlds.reference(key);
        facade.unload(reference);
        worlds.unbind(reference);
    }
    private void enable(PluginDescriptor.EnablePhase phase) {
        primary();
        for (String id : plan.serverOrder()) {
            var host = hosts.stream().filter(value -> value.identity().id().equals(id)).findFirst().orElseThrow();
            if (host.descriptor().enablePhase() == phase && controller.state(id) == PluginState.LOADED) enable(host);
        }
        reportFailures();
    }
    private void enable(PluginHostAdapter host) {
        primary();
        controller.checkIdle();
        if (controller.state(host.identity().id()) == PluginState.ENABLED) return;
        Plugin plugin = host.loader().getPlugin();
        if (commandsRegistered.add(plugin)) {
            // Paper plugins register their commands in code; legacy YAML must not reserve those labels.
            if (host.descriptor().kind() == PluginDescriptor.Kind.LEGACY) {
                commandMap.registerAll(plugin.getName(), org.bukkit.command.PluginCommandYamlParser.parse(plugin));
            }
            for (var permission : plugin.getDescription().getPermissions()) {
                try { facade.server().getPluginManager().addPermission(permission); }
                catch (IllegalArgumentException duplicate) {
                    plugin.getLogger().log(Level.WARNING, "Permission '" + permission.getName() + "' is already registered", duplicate);
                }
            }
        }
        controller.enable(host.identity().id());
    }
    private void reportFailures() {
        var diagnostics = controller.diagnostics();
        for (var diagnostic : diagnostics) Logger.getLogger("Meldrite.Plugins").log(Level.SEVERE, diagnostic.message(), diagnostic.cause());
        if (diagnostics.stream().anyMatch(diagnostic -> diagnostic.code().startsWith("PLUGIN_")
                && diagnostic.code().endsWith("_FAILED"))) {
            var failure = new IllegalStateException("PLUGIN_LIFECYCLE_FAILURES: " + diagnostics);
            for (var diagnostic : diagnostics) if (diagnostic.cause() != null) failure.addSuppressed(diagnostic.cause());
            throw failure;
        }
    }
    public void tick() { primary(); if (!closed) { facade.tickEntitySchedulers(); ticks.tick(execution.currentTick()); } }
    public String workerStatus() {
        var background = async.statistics();
        var compute = dev.meldrite.paper.map.VectorMapColors.workerStatistics();
        return "Async: limit=" + background.threads() + ", active=" + background.active()
                + ", queued=" + background.queued() + "/" + background.queueCapacity()
                + ", completed=" + background.completed() + ", rejected=" + background.rejected()
                + ", deferred=" + ticks.deferredCount() + ", oldest deferred ticks=" + ticks.oldestDeferredTicks()
                + ", deferred retries=" + ticks.asyncRetries()
                + " | Compute: lanes=" + compute.parallelism() + ", active=" + compute.active()
                + ", queued=" + compute.queued() + "/" + compute.queueCapacity()
                + ", completed=" + compute.completed() + ", caller fallbacks=" + compute.callerFallbacks()
                + ", vector=" + dev.meldrite.paper.map.VectorMapColors.vectorBits() + " bits";
    }
    public int remapCalls() { return remaps.get(); }
    public long enabledPlugins() { primary(); return plan.serverOrder().stream().filter(id -> controller.state(id) == PluginState.ENABLED).count(); }
    private PluginManager pluginManager() {
        var existing = pluginManager;
        if (existing != null) return existing;
        synchronized (this) {
            if (pluginManager == null) {
                pluginManager = (PluginManager) Proxy.newProxyInstance(
                        PluginManager.class.getClassLoader(), new Class<?>[]{PluginManager.class}, (proxy, method, args) -> {
                            if (method.getName().equals("getPlugin") && args != null && args.length == 1
                                    && args[0] instanceof String name) {
                                return pluginByName(name);
                            }
                            if (method.getName().equals("getPlugins")) {
                                return hosts.stream().map(host -> host.loader().getPlugin())
                                        .filter(Objects::nonNull).toArray(Plugin[]::new);
                            }
                            if (method.getName().equals("isPluginEnabled")) {
                                Plugin target = args != null && args.length == 1 && args[0] instanceof Plugin plugin
                                        ? plugin : args != null && args.length == 1 && args[0] instanceof String name
                                        ? pluginByName(name) : null;
                                return target != null && hosts.stream().anyMatch(host -> host.loader().getPlugin() == target
                                        && controller != null && controller.state(host.identity().id()) == PluginState.ENABLED);
                            }
                            if (method.getName().equals("disablePlugin") && args != null && args.length == 1
                                    && args[0] instanceof Plugin target) {
                                hosts.stream().filter(host -> host.loader().getPlugin() == target).findFirst()
                                        .ifPresent(host -> controller.disableFromPlugin(host.identity().id()));
                                return null;
                            }
                            if (method.getName().equals("enablePlugin") && args != null && args.length == 1
                                    && args[0] instanceof Plugin target) {
                                hosts.stream().filter(host -> host.loader().getPlugin() == target).findFirst()
                                        .ifPresent(this::enable);
                                return null;
                            }
                            if (method.getName().equals("disablePlugins")) {
                                shutdownPlugins(false);
                                return null;
                            }
                            if (method.getName().equals("clearPlugins")) {
                                clearPluginHosts();
                                return null;
                            }
                            if (method.getName().equals("loadPlugin") && args != null && args.length == 1
                                    && args[0] instanceof java.io.File file) {
                                throw new UnsupportedOperationException("DYNAMIC_PLUGIN_LOAD_REQUIRES_RESTART: " + file);
                            }
                            if (method.getName().equals("loadPlugins") && args != null && args.length == 1
                                    && args[0] instanceof java.io.File directory) {
                                throw new UnsupportedOperationException("DYNAMIC_PLUGIN_LOAD_REQUIRES_RESTART: " + directory);
                            }
                            if (method.getName().equals("registerEvents") && args != null && args.length == 2
                                    && args[0] instanceof org.bukkit.event.Listener listener
                                    && args[1] instanceof Plugin plugin) {
                                events.registerEvents(listener, plugin, scope(plugin));
                                return null;
                            }
                            if (method.getName().equals("registerEvent") && args != null
                                    && (args.length == 5 || args.length == 6)
                                    && args[0] instanceof Class<?> eventType
                                    && org.bukkit.event.Event.class.isAssignableFrom(eventType)
                                    && args[1] instanceof org.bukkit.event.Listener listener
                                    && args[2] instanceof org.bukkit.event.EventPriority priority
                                    && args[3] instanceof org.bukkit.plugin.EventExecutor executor
                                    && args[4] instanceof Plugin plugin) {
                                boolean ignoreCancelled = args.length == 6 && Boolean.TRUE.equals(args[5]);
                                events.registerEvent(eventType.asSubclass(org.bukkit.event.Event.class), listener, priority,
                                        executor, plugin, ignoreCancelled, scope(plugin));
                                return null;
                            }
                            if (method.getName().equals("callEvent") && args != null && args.length == 1
                                    && args[0] instanceof org.bukkit.event.Event event) {
                                events.callEvent(event);
                                return null;
                            }
                            if (method.getDeclaringClass() == Object.class) {
                                return switch (method.getName()) {
                                    case "toString" -> "MeldritePluginManager";
                                    case "hashCode" -> System.identityHashCode(proxy);
                                    case "equals" -> proxy == args[0];
                                    default -> null;
                                };
                            }
                            throw new UnsupportedOperationException("UNSUPPORTED_OPERATION: org/bukkit/plugin/PluginManager#"
                                    + method.getName());
                        });
            }
            return pluginManager;
        }
    }
    private Plugin pluginByName(String name) {
        if (name == null) return null;
        return hosts.stream().map(host -> host.loader().getPlugin())
                .filter(Objects::nonNull)
                .filter(plugin -> plugin.getName().equalsIgnoreCase(name))
                .findFirst().orElse(null);
    }
    private synchronized PluginCommand pluginCommand(String name) {
        if (name == null || name.isBlank()) return null;
        var command = commandMap.getCommand(name);
        return command instanceof PluginCommand pluginCommand ? pluginCommand : null;
    }
    private CommandMap commandMap() { return commandMap; }
    private org.bukkit.inventory.ItemFactory itemFactory() { return itemFactory; }
    @Override public void close() throws Exception {
        primary(); if (closed) return; closed = true;
        var failure = new Exception("PROFILE_CLEANUP_FAILED");
        if (facade != null) {
            try { ((ServerAdapter) facade.server()).markStopping(); }
            catch (Throwable cause) { failure.addSuppressed(cause); }
        }
        while (!owned.isEmpty()) try { owned.pop().close(); } catch (Throwable cause) { failure.addSuppressed(cause); }
        if (failure.getSuppressed().length != 0) throw failure;
    }
    /** Public concrete server type exposes the Paper server API to reflection. */
    public static class ProfileServer extends ServerAdapter {
        private final ProfileBootstrap runtime;
        public ProfileServer(FacadeContext context, ProfileBootstrap runtime) { super(context); this.runtime = runtime; }
        @Override public org.bukkit.plugin.PluginManager getPluginManager() { return runtime.pluginManager(); }
        @Override public org.bukkit.command.CommandMap getCommandMap() { return runtime.commandMap(); }
        @Override public org.bukkit.command.PluginCommand getPluginCommand(String name) { return runtime.pluginCommand(name); }
        /** Runs a version-owned callback with the same ownership rules as plugin commands. */
        public <T> T callPluginCallback(Plugin owner, java.util.concurrent.Callable<T> callback) throws Exception {
            runtime.primary();
            if (!owner.isEnabled() || runtime.scope(owner).isClosed()) {
                throw new IllegalStateException("PLUGIN_CALLBACK_OWNER_CLOSED: " + owner.getName());
            }
            if (!(owner.getClass().getClassLoader() instanceof PluginRealm realm)) {
                throw new IllegalArgumentException("UNSUPPORTED_PLUGIN_REALM: " + owner.getName());
            }
            return runtime.engine.withContext(realm, callback);
        }
        @Override public boolean dispatchCommand(org.bukkit.command.CommandSender sender, String command) throws org.bukkit.command.CommandException {
            Objects.requireNonNull(command, "command");
            int separator = command.indexOf(' ');
            String label = (separator < 0 ? command : command.substring(0, separator)).toLowerCase(Locale.ENGLISH);
            var target = runtime.commandMap.getCommand(label);
            ClassLoader loader = target instanceof org.bukkit.command.PluginIdentifiableCommand owned
                    ? owned.getPlugin().getClass().getClassLoader() : target == null ? null : target.getClass().getClassLoader();
            if (!(loader instanceof PluginRealm realm)) return runtime.commandMap.dispatch(sender, command);
            try { return runtime.engine.withContext(realm, () -> runtime.commandMap.dispatch(sender, command)); }
            catch (RuntimeException | Error failure) { throw failure; }
            catch (Exception failure) { throw new org.bukkit.command.CommandException("Plugin command failed: " + label, failure); }
        }
        @Override public org.bukkit.scheduler.BukkitScheduler getScheduler() { return runtime.scheduler; }
        @Override public io.papermc.paper.threadedregions.scheduler.AsyncScheduler getAsyncScheduler() { return runtime.paperScheduler; }
        @Override public io.papermc.paper.threadedregions.scheduler.RegionScheduler getRegionScheduler() { return runtime.paperScheduler; }
        @Override public io.papermc.paper.threadedregions.scheduler.GlobalRegionScheduler getGlobalRegionScheduler() { return runtime.paperScheduler; }
        @Override public org.bukkit.inventory.ItemFactory getItemFactory() { return runtime.itemFactory(); }
        @Override public org.bukkit.plugin.ServicesManager getServicesManager() { return runtime.services; }
        @Override public void reload() { runtime.reload(this::validateReload, this::clearPluginState, this::reloadServerResources, this::publishReloadedPlugins); }
        /** Version-owned resources stay outside the shared plugin lifecycle. */
        protected void validateReload() {
            for (var world : getWorlds()) {
                rejectPluginWorldCallback(world, world.getGenerator(), "generator");
                rejectPluginWorldCallback(world, world.getBiomeProvider(), "biome provider");
                for (var populator : world.getPopulators()) rejectPluginWorldCallback(world, populator, "populator");
            }
        }
        private static void rejectPluginWorldCallback(org.bukkit.World world, Object callback, String kind) {
            if (callback != null && callback.getClass().getClassLoader() instanceof dev.meldrite.plugin.classloading.PluginRealm realm) {
                throw new IllegalStateException("PLUGIN_RELOAD_WORLD_CALLBACK: " + world.getName() + " uses " + kind
                        + " from " + realm.pluginId() + "; unload the world or restart the server");
            }
        }
        protected void clearPluginState() { }
        protected void reloadServerResources() { }
        protected void publishReloadedPlugins() { syncCommands(); }
        /** Version-specific servers publish the command map to their native dispatcher. */
        public void syncCommands() { }
    }
}
