package dev.meldrite.paper;
import dev.meldrite.paper.compat.LegacyPluginRemapping;
import dev.meldrite.paper.compat.PluginRemapping;
import dev.meldrite.plugin.classloading.*;
import dev.meldrite.plugin.runtime.PluginDiscovery.DiscoveredPlugin;
import dev.meldrite.plugin.spi.*;
import io.papermc.paper.plugin.loader.*;
import io.papermc.paper.plugin.loader.library.ClassPathLibrary;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.util.*;
import java.util.logging.Logger;
import net.kyori.adventure.text.logger.slf4j.ComponentLogger;
import org.bukkit.Server;
import org.eclipse.aether.DefaultRepositoryCache;
import org.eclipse.aether.DefaultRepositorySystemSession;
import org.eclipse.aether.DefaultSessionData;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.repository.WorkspaceReader;
import org.eclipse.aether.repository.WorkspaceRepository;
import org.eclipse.aether.resolution.DependencyRequest;
import org.eclipse.aether.resolution.DependencyResolutionException;
import org.eclipse.aether.util.repository.SimpleArtifactDescriptorPolicy;
public final class PaperProviderAdapter {
    private final PluginLoaderEngine engine;private final Server server;private final Path dataRoot;private final LibraryResolver resolver;
    private final PluginRemapping remapping;
    public PaperProviderAdapter(PluginLoaderEngine engine, Server server, Path dataRoot, LibraryResolver resolver) {
        this(engine, server, dataRoot, resolver, new LegacyPluginRemapping());
    }
    public PaperProviderAdapter(PluginLoaderEngine engine, Server server, Path dataRoot, LibraryResolver resolver,
                                PluginRemapping remapping) {
        this.engine = engine;
        this.server = server;
        this.dataRoot = dataRoot.toAbsolutePath().normalize();
        this.resolver = Objects.requireNonNull(resolver);
        this.remapping = Objects.requireNonNull(remapping);
    }
    private final Map<String,MeldriteConfiguredClassLoader> registered=new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String,PhaseVisibilityPolicy> policies=new LinkedHashMap<>();
    public List<PluginHostAdapter> prepare(List<DiscoveredPlugin> discovered,LoadPlan plan)throws Exception {
        List<PluginHostAdapter> hosts=new ArrayList<>();
        String current="unknown";List<String> failures=new ArrayList<>();List<Throwable> causes=new ArrayList<>();try{for(var found:discovered){
            PluginDescriptor descriptor=found.descriptor();String id=descriptor.identity().id();current=id;Path data=dataRoot.resolve(id).normalize();if(!data.startsWith(dataRoot)||data.equals(dataRoot))throw new IllegalArgumentException("INVALID_PLUGIN_DATA_PATH: "+id);Files.createDirectories(data);
            var metadata=PluginMetaAdapter.create(descriptor);var logger=Logger.getLogger("Meldrite.Plugin."+id);var context=new BootstrapContextAdapter(metadata.meta(),data,ComponentLogger.logger(logger.getName()),found.jar());List<Path> libraries=new ArrayList<>();
            try {
            if(descriptor.loader().isPresent())try(var initial=engine.open(id+"/loader",found.jar(),List.of(),TransformContext.Access.API_ONLY,new PaperVisibilityPolicy(Map.of()))){
                PluginClasspathBuilder builder=new PluginClasspathBuilder(){
                    public PluginClasspathBuilder addLibrary(ClassPathLibrary library){
                        List<Path> declared = new ArrayList<>();
                        try {
                            library.register(declared::add);
                        } catch (RuntimeException failure) {
                            List<Path> fallback;
                            try { fallback = localLibraryFallback(library); }
                            catch (ReflectiveOperationException | DependencyResolutionException | RuntimeException localFailure) {
                                failure.addSuppressed(localFailure);
                                throw failure;
                            }
                            if (fallback.isEmpty()) throw failure;
                            declared.clear();
                            declared.addAll(fallback);
                            Logger.getLogger("Meldrite.Plugin." + id).warning("Paper library resolver failed; using verified local cache for " + id + ": " + failure.getMessage());
                        }
                        List<Path> accepted = new ArrayList<>();
                        for (Path path : declared) try { accepted.addAll(resolver.acceptJar(path)); }
                        catch (IOException failure) { throw new IllegalStateException("PLUGIN_LIBRARY_FAILED: " + id + " " + path + ": " + failure.getMessage(), failure); }
                        libraries.addAll(accepted);
                        return this;
                    }
                    public BootstrapContextAdapter getContext(){return context;}
                };
                engine.withContext(initial,()->{var loader=initial.loadClass(descriptor.loader().orElseThrow()).asSubclass(PluginLoader.class).getConstructor().newInstance();loader.classloader(builder);return loader;});
            }
            if(descriptor.kind()==PluginDescriptor.Kind.LEGACY)libraries.addAll(resolver.resolve(metadata.description().getLibraries()));
            var policy=new PhaseVisibilityPolicy(new PaperVisibilityPolicy(plan.bootstrapVisibility()));policies.put(id,policy);
                var access = remapping.requiresInternalAccess(id, found.jar(), libraries)
                        ? TransformContext.Access.INTERNAL : TransformContext.Access.API_ONLY;
                ClassTransform preparation=metadata.meta().getAPIVersion()==null?(bytes,c)->bytes:new dev.meldrite.paper.compat.ModernMaterialTransform();
                var configured=(MeldriteConfiguredClassLoader)engine.open(id,found.jar(),libraries,access,policy,preparation,(e,p,l,a,c,t,v)->new MeldriteConfiguredClassLoader(e,p,l,a,c,t,v,server,metadata,data,logger,registered));registered.put(id,configured);
                hosts.add(new PluginHostAdapter(descriptor,new PluginScope(),engine,configured,context));
            } catch (Throwable failure) {
                failures.add(id + ": " + failure.getMessage());
                causes.add(new IllegalStateException("Plugin provider failed: " + id, failure));
            }
        }
        if (!failures.isEmpty()) {
            var failure = new IllegalStateException("PLUGIN_PROVIDER_FAILURES: " + failures);
            causes.forEach(failure::addSuppressed);
            throw failure;
        }
        return List.copyOf(hosts);
        }catch(Exception|Error failure){
            List<PluginHostAdapter> reverse=new ArrayList<>(hosts);Collections.reverse(reverse);for(var host:reverse){try{host.close();}catch(Throwable cleanup){if(cleanup!=failure)failure.addSuppressed(cleanup);}policies.remove(host.identity().id());}
            policies.remove(current);throw new IllegalStateException("PLUGIN_PROVIDER_FAILED: "+current+": "+failure.getMessage(),failure);
        }
    }
    public void bootstrap(List<PluginHostAdapter> hosts,LoadPlan plan)throws Exception {
        Map<String,PluginHostAdapter> byId=new LinkedHashMap<>();hosts.forEach(host->byId.put(host.identity().id(),host));
        Map<String,String> aliases=new HashMap<>();hosts.forEach(host->{aliases.put(host.identity().id(),host.identity().id());host.descriptor().provides().forEach(alias->aliases.put(alias,host.identity().id()));});
        for(String id:plan.bootstrapOrder()){
            var host=byId.get(id);Throwable blocked=null;
            for(DependencyEdge edge:host.descriptor().dependencies())if(edge.phase()==DependencyEdge.Phase.BOOTSTRAP&&edge.required()){
                var target=byId.get(aliases.get(edge.target()));if(target!=null&&target.bootstrapFailure().isPresent()){blocked=new IllegalStateException("BLOCKED_BOOTSTRAP_DEPENDENCY: "+id+" -> "+edge.target(),target.bootstrapFailure().get());break;}
            }
            if(blocked!=null)host.rejectBootstrap(blocked);
            else try{host.bootstrap();}catch(Throwable failure){if(failure instanceof InterruptedException)Thread.currentThread().interrupt();host.rejectBootstrap(failure);java.util.logging.Logger.getLogger("Meldrite.Plugin."+id).log(java.util.logging.Level.SEVERE,"Plugin bootstrap failed: "+id,failure);}
        }
        boolean changed;
        do{changed=false;for(PluginHostAdapter host:hosts){if(host.bootstrapFailure().isPresent())continue;
            for(DependencyEdge edge:host.descriptor().dependencies())if(edge.phase()==DependencyEdge.Phase.BOOTSTRAP&&edge.required()){
                var target=byId.get(aliases.get(edge.target()));if(target!=null&&target.bootstrapFailure().isPresent()){host.rejectBootstrap(new IllegalStateException("BLOCKED_BOOTSTRAP_DEPENDENCY: "+host.identity().id()+" -> "+edge.target(),target.bootstrapFailure().get()));changed=true;break;}
            }
        }}while(changed);
        for(PluginHostAdapter host:hosts){var policy=policies.get(host.identity().id());policy.use(host.loader().getConfiguration() instanceof org.bukkit.plugin.PluginDescriptionFile?new LegacyVisibilityPolicy(plan.visibilityGraph(),java.util.logging.Logger.getLogger("Meldrite.Plugin."+host.identity().id())::warning):new PaperVisibilityPolicy(plan.visibilityGraph()));}
    }

    /** Resolve the complete Maven graph offline before admitting any recovered JAR. */
    @SuppressWarnings("unchecked")
    private List<Path> localLibraryFallback(ClassPathLibrary library)
            throws ReflectiveOperationException, DependencyResolutionException {
        if (library.getClass() != MavenLibraryResolver.class) return List.of();
        RepositorySystem repository = (RepositorySystem) mavenField(library, "repository");
        DefaultRepositorySystemSession original = (DefaultRepositorySystemSession) mavenField(library, "session");
        List<Dependency> dependencies = (List<Dependency>) mavenField(library, "dependencies");
        List<RemoteRepository> repositories = (List<RemoteRepository>) mavenField(library, "repositories");
        var session = new DefaultRepositorySystemSession(original)
                .setOffline(true)
                .setCache(new DefaultRepositoryCache())
                .setData(new DefaultSessionData())
                .setArtifactDescriptorPolicy(new SimpleArtifactDescriptorPolicy(false, false))
                .setWorkspaceReader(new LocalMavenCache(original.getWorkspaceReader(), localLibraryRoots()));
        var request = new CollectRequest((Dependency) null, dependencies,
                repository.newResolutionRepositories(session, repositories));
        var result = repository.resolveDependencies(session, new DependencyRequest(request, null));
        List<Path> paths = new ArrayList<>();
        for (var resolved : result.getArtifactResults()) {
            if (!resolved.isResolved()) throw new IllegalStateException("INCOMPLETE_LOCAL_MAVEN_GRAPH: " + resolved);
            paths.add(resolved.getArtifact().getFile().toPath());
        }
        return List.copyOf(paths);
    }

    private static Object mavenField(ClassPathLibrary library, String name) throws ReflectiveOperationException {
        Field field = MavenLibraryResolver.class.getDeclaredField(name);
        if (!field.trySetAccessible()) throw new IllegalAccessException("Cannot read Paper Maven resolver " + name);
        return field.get(library);
    }

    private static Path cachedFile(Path directory, String fileName) {
        if (!Files.isDirectory(directory)) return null;
        Path direct = directory.resolve(fileName);
        if (Files.isRegularFile(direct)) return direct;
        try (var hashes = Files.list(directory)) {
            for (Path hash : hashes.sorted().toList()) {
                Path candidate = hash.resolve(fileName);
                if (Files.isRegularFile(candidate)) return candidate;
            }
        } catch (IOException failure) { throw new UncheckedIOException("Cannot read Maven cache " + directory, failure); }
        return null;
    }

    private List<Path> localLibraryRoots() {
        LinkedHashSet<Path> roots = new LinkedHashSet<>();
        Path home = Path.of(System.getProperty("user.home", "."));
        roots.add(home.resolve(".m2/repository"));
        roots.add(home.resolve(".gradle/caches/modules-2/files-2.1"));
        Path parent = dataRoot.getParent();
        if (parent != null && parent.getParent() != null) roots.add(parent.getParent().resolve("libraries"));
        roots.add(Path.of("libraries").toAbsolutePath().normalize());
        return List.copyOf(roots);
    }

    private static final class LocalMavenCache implements WorkspaceReader {
        private final WorkspaceReader delegate;
        private final List<Path> roots;
        private final WorkspaceRepository repository;

        private LocalMavenCache(WorkspaceReader delegate, List<Path> roots) {
            this.delegate = delegate;
            this.roots = roots;
            this.repository = new WorkspaceRepository("meldrite-local-cache", roots);
        }

        @Override public WorkspaceRepository getRepository() { return repository; }

        @Override public File findArtifact(Artifact artifact) {
            if (delegate != null) {
                File file = delegate.findArtifact(artifact);
                if (file != null) return file;
            }
            String classifier = artifact.getClassifier().isEmpty() ? "" : "-" + artifact.getClassifier();
            String name = artifact.getArtifactId() + "-" + artifact.getVersion() + classifier + "." + artifact.getExtension();
            for (Path root : roots) {
                Path maven = root.resolve(artifact.getGroupId().replace('.', '/')).resolve(artifact.getArtifactId())
                        .resolve(artifact.getBaseVersion()).resolve(name);
                if (Files.isRegularFile(maven)) return maven.toFile();
                Path gradle = root.resolve(artifact.getGroupId()).resolve(artifact.getArtifactId()).resolve(artifact.getVersion());
                Path file = cachedFile(gradle, name);
                if (file != null) return file.toFile();
            }
            return null;
        }

        @Override public List<String> findVersions(Artifact artifact) {
            Set<String> versions = new LinkedHashSet<>();
            if (delegate != null) versions.addAll(delegate.findVersions(artifact));
            for (Path root : roots) {
                for (Path directory : List.of(root.resolve(artifact.getGroupId().replace('.', '/')).resolve(artifact.getArtifactId()),
                        root.resolve(artifact.getGroupId()).resolve(artifact.getArtifactId()))) {
                    if (!Files.isDirectory(directory)) continue;
                    try (var entries = Files.list(directory)) {
                        for (Path version : entries.filter(Files::isDirectory).sorted().toList()) {
                            String value = version.getFileName().toString();
                            if (findArtifact(artifact.setVersion(value)) != null) versions.add(value);
                        }
                    } catch (IOException failure) { throw new UncheckedIOException("Cannot read Maven versions " + directory, failure); }
                }
            }
            return List.copyOf(versions);
        }
    }

}
