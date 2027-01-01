package dev.meldrite.paper.facade;
import dev.meldrite.bridge.ExecutionPort;
import dev.meldrite.bridge.AudienceMessage;
import dev.meldrite.bridge.NetworkAudiencePort;
import dev.meldrite.adventure.AudienceHandle;
import dev.meldrite.adventure.AudienceService;
import dev.meldrite.adventure.ComponentCodec;
import dev.meldrite.adventure.MessagePolicy;
import dev.meldrite.craft.*;
import dev.meldrite.foundation.*;
import dev.meldrite.service.*;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.logging.Logger;
import org.bukkit.*;
import org.bukkit.entity.*;
/** Typed profile composition; all facade creation passes through one neutral factory. */
public final class FacadeContext implements AutoCloseable {
    public record ServerInfo(String name,String version,String bukkitVersion,String minecraftVersion,Path pluginsDirectory,Logger logger){public ServerInfo{Objects.requireNonNull(name);Objects.requireNonNull(version);Objects.requireNonNull(bukkitVersion);Objects.requireNonNull(minecraftVersion);Objects.requireNonNull(pluginsDirectory);Objects.requireNonNull(logger);}}
    private final EntityService entities;private final WorldService worlds;private final ExecutionPort execution;private final ServerInfo info;
    private final Map<EntityHandle,EntityService.Identity> identities=new ConcurrentHashMap<>();
    // Location weakly references its world, so loaded worlds own their published facades.
    private final Map<WorldService.Reference,World> liveWorlds=new HashMap<>();
    private List<WorldService.Reference> indexedWorlds;
    private Map<NamespacedKey,List<WorldService.Reference>> worldsByKey;
    private FacadeFactory<Entity,World> factory;
    private boolean factoryUsed;
    private Function<BlockDelegate,org.bukkit.block.Block> blockCreator;
    private volatile boolean worldsReady,closed;
    private volatile dev.meldrite.paper.scheduler.EntitySchedulerService entitySchedulers;
    private volatile AudienceService audiences;
    private final Map<AudienceMessage.Target,EntityDelegate> playerAudiences=new ConcurrentHashMap<>();
    private long audienceGeneration;
    private final Server server;
    public FacadeContext(EntityService entities,WorldService worlds,ExecutionPort execution,ServerInfo info){this(entities,worlds,execution,info,ServerAdapter::new);}
    public FacadeContext(EntityService entities,WorldService worlds,ExecutionPort execution,ServerInfo info,Function<FacadeContext,Server> serverCreator){this.entities=Objects.requireNonNull(entities);this.worlds=Objects.requireNonNull(worlds);this.execution=Objects.requireNonNull(execution);this.info=Objects.requireNonNull(info);factory=new FacadeFactory<>(entities,worlds,d->new EntityAdapter(d,this),d->new PlayerAdapter(d,this),d->new WorldAdapter(d,this));server=Objects.requireNonNull(serverCreator.apply(this));var materials=new dev.meldrite.paper.registry.MaterialProjection();blockCreator=d->new BlockAdapter(d,this,materials);}
    public synchronized void installCreators(Function<EntityDelegate,Entity> entity,Function<EntityDelegate,Entity> player,Function<WorldDelegate,World> world){requireOpen();if(factoryUsed)throw new IllegalStateException("FACADE_FACTORY_ALREADY_USED");factory=new FacadeFactory<>(entities,worlds,entity,player,world);}
    public synchronized void installBlockCreator(Function<BlockDelegate,org.bukkit.block.Block> creator){requireOpen();if(factoryUsed)throw new IllegalStateException("FACADE_FACTORY_ALREADY_USED");blockCreator=Objects.requireNonNull(creator);}
    public synchronized org.bukkit.block.Block block(BlockPosition position){available();factoryUsed=true;return factory.block(worlds.reference(position.world()),position,blockCreator);}
    public Optional<Entity> entityForHandle(EntityHandle handle){available();EntityService.Identity identity=identities.get(handle);return identity==null||!entities.valid(identity)?Optional.empty():Optional.of(resolveEntity(identity));}
    public ServerInfo info(){return info;}public Server server(){return server;}public boolean primaryThread(){return execution.isPrimaryThread();}
    public synchronized void installEntitySchedulers(dev.meldrite.paper.scheduler.EntitySchedulerService service){requireOpen();if(entitySchedulers!=null)throw new IllegalStateException("ENTITY_SCHEDULERS_ALREADY_INSTALLED");entitySchedulers=Objects.requireNonNull(service);}
    public io.papermc.paper.threadedregions.scheduler.EntityScheduler entityScheduler(java.util.function.BooleanSupplier present,boolean retired){requireOpen();var service=entitySchedulers;if(service==null)throw new IllegalStateException("ENTITY_SCHEDULERS_NOT_INSTALLED");return service.create(present,retired);}
    public void retireEntityScheduler(io.papermc.paper.threadedregions.scheduler.EntityScheduler scheduler){var service=entitySchedulers;if(service!=null)service.retire(scheduler);}
    public void tickEntitySchedulers(){var service=entitySchedulers;if(service!=null)service.tick();}
    public synchronized void installAudiences(NetworkAudiencePort network,ComponentCodec codec) {
        requireOpen();
        if(audiences!=null)throw new IllegalStateException("AUDIENCES_ALREADY_INSTALLED");
        var transport=new NetworkAudiencePort() {
            @Override public void send(String identity,byte[] component){network.send(identity,component);}
            @Override public void send(AudienceMessage message) {
                EntityDelegate delegate=playerAudiences.get(message.target());
                if(delegate==null||!delegate.valid())throw new IllegalStateException("STALE_AUDIENCE");
                var handle=delegate.identity().handle();
                var target=new AudienceMessage.Target("player",handle.uuid().toString(),handle.generation());
                network.send(new AudienceMessage(target,message.channel(),message.components(),message.times(),message.bossBar(),message.chat()));
            }
        };
        audiences=new AudienceService(transport,execution,codec,target->{
            EntityDelegate delegate=playerAudiences.get(target);
            return !closed&&delegate!=null&&(!execution.isPrimaryThread()||delegate.valid());
        },new MessagePolicy(target->true),(target,failure)->info.logger().log(
                java.util.logging.Level.SEVERE,"Audience delivery failed for "+target.identity(),failure));
    }
    public AudienceService audiences() {
        requireOpen();
        var service=audiences;
        if(service==null)throw new UnsupportedOperationException("UNSUPPORTED_CAPABILITY: audience.channel-transport");
        return service;
    }
    public synchronized AudienceHandle openPlayerAudience(EntityDelegate delegate) {
        available();
        if(!delegate.identity().player())throw new IllegalArgumentException("AUDIENCE_REQUIRES_PLAYER");
        var service=audiences();
        var target=new AudienceMessage.Target("player",delegate.identity().handle().uuid().toString(),++audienceGeneration);
        playerAudiences.put(target,delegate);
        try {
            return service.open(AudienceHandle.Kind.PLAYER,target.identity(),target.generation(),Locale.ROOT);
        } catch(RuntimeException|Error failure) {
            playerAudiences.remove(target,delegate);
            throw failure;
        }
    }
    public void retirePlayerAudience(AudienceHandle handle) {
        try{handle.close();}finally{playerAudiences.remove(handle.target());}
    }
    public boolean entitiesReady(){return worldsReady&&!closed;}
    public synchronized void markWorldsReady(){worlds.requirePrimary();if(closed)throw new IllegalStateException("FACADE_CONTEXT_CLOSED");worldsReady=true;}
    public synchronized Entity entity(EntityService.Identity identity){
        requireOpen();
        factoryUsed=true;
        var facade=factory.entity(identity);
        // The event gateway can describe a player with id 0 after the native path
        // published it. Keep the binding of the actual cached wrapper in the index.
        var published = facade instanceof EntityAdapter entity ? entity.delegate.identity()
                : facade instanceof PlayerAdapter player ? player.delegate.identity() : identity;
        if (!published.handle().equals(identity.handle()) || !published.world().equals(identity.world())
                || published.player() != identity.player()) throw new IllegalStateException("ENTITY_FACADE_IDENTITY_MISMATCH");
        identities.put(identity.handle(),published);
        return facade;
    }
    // Lookups on a snapshot of the index must never publish a retired binding again.
    private synchronized Entity resolveEntity(EntityService.Identity identity){requireOpen();return factory.entity(identity);}
    synchronized void retireIdentity(EntityService.Identity identity) {
        // A callback may have rebound the same handle, even to an equal record.
        if (identities.get(identity.handle()) == identity) identities.remove(identity.handle());
    }
    synchronized void restoreIdentity(EntityDelegate delegate) {
        if (closed || !delegate.valid()) return;
        var identity = delegate.identity();
        identities.putIfAbsent(identity.handle(),identity);
    }
    public synchronized Entity projectEntity(EntityHandle handle,int nativeId,boolean player,String name){
        available();worlds.requirePrimary();
        long generation = (long) nativeId + 1;
        var projected = handle.generation() == generation ? handle : new EntityHandle(handle.world(), handle.uuid(), generation);
        var existing = identities.get(projected);
        if (existing != null && existing.nativeId() == nativeId && existing.player() == player) {
            return factory.entity(existing);
        }
        return entity(new EntityService.Identity(projected,worlds.reference(handle.world()),nativeId,player,name));
    }
    public synchronized void rebindEntity(EntityDelegate delegate,EntityHandle handle,int nativeId,String name,Entity facade){
        available();worlds.requirePrimary();
        var previous=delegate.identity();
        var replacement=new EntityService.Identity(handle,worlds.reference(handle.world()),nativeId,previous.player(),name);
        factory.rebind(delegate,replacement,facade);
        retireIdentity(previous);identities.put(handle,replacement);
    }
    public Entity spawn(WorldDelegate delegate,Location location,EntityType type){
        available();Objects.requireNonNull(location);Objects.requireNonNull(type);var reference=delegate.reference();
        if(location.getWorld()!=world(reference))throw new IllegalArgumentException("FOREIGN_SPAWN_WORLD");
        if(!type.isSpawnable())throw new IllegalArgumentException("UNSPAWNABLE_ENTITY_TYPE: "+type);
        var key=type.getKey();var identity=entities.spawn(reference,new ResourceKey("minecraft","entity_type",key.getNamespace(),key.getKey()),dev.meldrite.paper.entity.EntityProjection.position(reference.key(),location));return entity(identity);
    }
    public synchronized World world(WorldService.Reference reference){
        requireOpen();
        if(!worlds.valid(reference))throw new IllegalStateException("STALE_HANDLE: "+reference.key());
        World current=liveWorlds.get(reference);
        if(current!=null)return current;
        factoryUsed=true;
        return liveWorlds.computeIfAbsent(reference,factory::world);
    }
    public NamespacedKey key(WorldService.Reference reference){ResourceKey key=reference.key().key();return new NamespacedKey(key.entryNamespace(),key.entryPath());}
    private void requireOpen(){if(closed)throw new IllegalStateException("FACADE_CONTEXT_CLOSED");}
    private void available(){requireOpen();if(!worldsReady)throw new IllegalStateException("PHASE_UNAVAILABLE: worlds are not ready");}
    public List<World> worlds(){requireOpen();return worlds.worlds().stream().map(this::world).toList();}
    public List<Entity> entities(WorldService.Reference reference){available();if(!worlds.valid(reference))throw new IllegalStateException("STALE_HANDLE: "+reference.key());return identities.values().stream().filter(identity->identity.world().equals(reference)&&entities.valid(identity)).sorted(Comparator.comparing(i->i.handle().uuid())).map(this::resolveEntity).filter(Entity::isValid).toList();}
    public World worldByName(String name){requireOpen();return uniqueWorld(worlds.worlds().stream().filter(world->world.name().equalsIgnoreCase(name)).toList(),"AMBIGUOUS_WORLD_NAME");}
    public World worldByUid(UUID uid){requireOpen();return uniqueWorld(worlds.worlds().stream().filter(world->world.uid().equals(uid)).toList(),"AMBIGUOUS_WORLD_UID");}
    public synchronized World worldByKey(NamespacedKey key){
        requireOpen();
        var snapshot=worlds.worlds();
        if(indexedWorlds!=snapshot){
            // Distinct registry keys can project to the same Bukkit namespace and path.
            worldsByKey=snapshot.stream().collect(java.util.stream.Collectors.groupingBy(this::key));
            indexedWorlds=snapshot;
        }
        return uniqueWorld(worldsByKey.getOrDefault(key,List.of()),"AMBIGUOUS_WORLD_KEY");
    }
    private World uniqueWorld(List<WorldService.Reference> matches,String ambiguity){if(matches.size()>1)throw new IllegalStateException(ambiguity);return matches.isEmpty()?null:world(matches.get(0));}
    private List<EntityService.Identity> matching(UUID uuid,boolean player){available();return identities.values().stream().filter(identity->identity.handle().uuid().equals(uuid)&&(!player||identity.player())&&entities.valid(identity)&&resolveEntity(identity).isValid()).toList();}
    public Entity entityByUuid(UUID uuid){var matches=matching(uuid,false);if(matches.size()>1)throw new IllegalStateException("AMBIGUOUS_ENTITY_IDENTITY: "+uuid);return matches.isEmpty()?null:resolveEntity(matches.get(0));}
    public Player playerByUuid(UUID uuid){var matches=matching(uuid,true);if(matches.size()>1)throw new IllegalStateException("AMBIGUOUS_PLAYER_IDENTITY: "+uuid);return matches.isEmpty()?null:(Player)resolveEntity(matches.get(0));}
    public Player playerExact(String name){available();var matches=identities.values().stream().filter(identity->identity.player()&&identity.name().equalsIgnoreCase(name)&&entities.valid(identity)&&resolveEntity(identity).isValid()).toList();if(matches.size()>1)throw new IllegalStateException("AMBIGUOUS_PLAYER_NAME: "+name);return matches.isEmpty()?null:(Player)resolveEntity(matches.get(0));}
    public Collection<? extends Player> players(){available();return identities.values().stream().filter(identity->identity.player()&&entities.valid(identity)).sorted(Comparator.comparing(i->i.handle().uuid())).map(identity->(Player)resolveEntity(identity)).filter(Entity::isValid).toList();}
    public void remove(EntityDelegate delegate) {
        var identity = delegate.identity();
        delegate.remove();
        // Native removal can run lifecycle callbacks that rebind this facade.
        synchronized (this) {
            var current = identities.get(identity.handle());
            if (delegate.identity() == identity && (current == null || current == identity)) {
                identities.remove(identity.handle());
                factory.invalidateEntity(identity);
            }
        }
    }
    public synchronized void unload(WorldService.Reference reference){worlds.requirePrimary();liveWorlds.remove(reference);identities.entrySet().removeIf(entry->entry.getValue().world().equals(reference));factory.unload(reference);}
    @Override public synchronized void close(){
        worlds.requirePrimary();
        if(closed)return;
        try{if(audiences!=null)audiences.close();}
        finally{
            closed=true;
            try{for(var reference:worlds.worlds())unload(reference);}
            finally{liveWorlds.clear();indexedWorlds=null;worldsByKey=null;identities.clear();playerAudiences.clear();}
        }
    }
}
