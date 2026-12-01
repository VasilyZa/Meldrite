package dev.meldrite.v1201.compat;

import dev.meldrite.bridge.EntityPort;
import dev.meldrite.bridge.ExecutionPort;
import dev.meldrite.bridge.WorldPort;
import dev.meldrite.craft.EntityDelegate;
import dev.meldrite.foundation.EntityHandle;
import dev.meldrite.foundation.EntityPosition;
import dev.meldrite.foundation.ResourceKey;
import dev.meldrite.foundation.WorldKey;
import dev.meldrite.service.EntityService;
import dev.meldrite.service.WorldService;
import dev.meldrite.v1201.bridge.NativeWorldPort;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.phys.AABB;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Consumer;

/** Detached generation entities with an owner-thread lease and one deferred NBT publication. */
public final class NativeLimitedRegionEntities implements AutoCloseable {
    private static final ThreadLocal<NativeLimitedRegionEntities> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<Construction> CONSTRUCTION = new ThreadLocal<>();
    private record Construction(Entity entity, EntityDelegate delegate) { }
    private record Snapshot(ChunkAccess chunk, ChunkStatus status, List<CompoundTag> tags) { }
    private record OriginalRoot(Snapshot source, CompoundTag tag) { }
    private record Publication(Snapshot source, NativeLimitedRegionChunkAccess storage,
            List<CompoundTag> original, List<CompoundTag> replacement) { }
    private record Relation(Entity vehicle, List<Entity> passengers, double x, double y, double z,
            float yaw, float pitch, boolean deleted, long revision) { }

    static final class Entry {
        final NativeLimitedRegionEntities session;
        final Entity entity;
        final UUID uuid;
        final EntityDelegate delegate;
        CompoundTag original;
        CompoundTag baseline;
        Entity originalVehicle;
        List<Entity> originalPassengers;
        boolean originalEmptyPassengers;
        boolean editable = true;
        boolean deleted;
        long revision;
        CraftEntity facade;
        org.bukkit.entity.Entity view;

        Entry(NativeLimitedRegionEntities session, Entity entity, CompoundTag original) {
            this.session = session;
            this.entity = entity;
            this.uuid = entity.getUUID();
            this.original = original;
            this.delegate = new EntityDelegate(session.service, new EntityService.Identity(
                    new EntityHandle(session.key, uuid, 0), session.reference, entity.getId(), false,
                    entity.getName().getString()));
        }

        void readable() {
            session.requireOpen();
            session.requireIdentity(this);
        }

        void writable() {
            readable();
            if (deleted || entity.isRemoved()) throw new IllegalStateException("GENERATION_ENTITY_REMOVED");
            if (!editable) throw new UnsupportedOperationException("GENERATION_ENTITY_TREE_CROSSES_REGION");
        }
    }

    private WorldGenLevel access;
    private final CraftWorld world;
    private final BoundingBox bounds;
    private final Thread thread = Thread.currentThread();
    private final WorldKey key;
    private final WorldService.Reference reference;
    private final EntityService service;
    private final NativeLimitedRegionLiveEntities.Context liveContext;
    private final Map<Long, Snapshot> chunks = new LinkedHashMap<>();
    private final Map<Entity, Entry> entries = new LinkedHashMap<>();
    private final Map<UUID, Entry> identities = new LinkedHashMap<>();
    private final Map<Entity, OriginalRoot> roots = new IdentityHashMap<>();
    private boolean active = true;
    private boolean loaded;
    private boolean loading;
    private boolean committing;
    private boolean committed;
    private boolean serializing;
    private Map<Entity, Boolean> serializationNodes;
    private int operations;
    private volatile Throwable failure;

    public NativeLimitedRegionEntities(WorldGenLevel access, CraftWorld world, BoundingBox bounds) {
        this.access = Objects.requireNonNull(access);
        this.world = Objects.requireNonNull(world);
        this.bounds = bounds.clone();
        this.key = NativeWorldPort.key(access.getLevel());
        this.liveContext = NativeLimitedRegionLiveEntities.current(access.getLevel());
        ExecutionPort execution = new ExecutionPort() {
            @Override public boolean isPrimaryThread() { return active && Thread.currentThread() == thread; }
            @Override public void executePrimary(Runnable task) { requireOpen(); task.run(); }
            @Override public long currentTick() { requireOpen(); return NativeLimitedRegionEntities.this.access.getLevelData().getGameTime(); }
        };
        WorldPort worlds = requested -> {
            requireOpen();
            return key.equals(requested);
        };
        WorldService worldService = new WorldService(worlds, execution);
        this.reference = worldService.bind(key, world.getUID(), world.getName());
        this.service = new EntityService(new RegionEntityPort(), worldService);
    }

    public static NativeLimitedRegionEntities owner(Entity entity) {
        return entity instanceof NativeLimitedRegionEntityAccess owned ? owned.meldrite$generationEntityOwner() : null;
    }

    public static void capture(Entity entity) {
        NativeLimitedRegionEntities current = CURRENT.get();
        if (current == null) return;
        current.requireOwner();
        if (!(entity instanceof NativeLimitedRegionEntityAccess owned)) {
            throw new IllegalStateException("GENERATION_ENTITY_OWNERSHIP_MIXIN_MISSING");
        }
        if (owned.meldrite$generationEntityOwner() != null && owned.meldrite$generationEntityOwner() != current) {
            throw new IllegalStateException("GENERATION_ENTITY_FOREIGN_OWNER");
        }
        owned.meldrite$generationEntityOwner(current);
    }

    public static Entity constructionEntity(EntityDelegate delegate) {
        Construction construction = CONSTRUCTION.get();
        return construction != null && construction.delegate == delegate ? construction.entity : null;
    }

    static void requireCreationAccess(WorldGenLevel access) {
        NativeLimitedRegionEntities current = CURRENT.get();
        if (current == null || current.access != access) throw new IllegalStateException("GENERATION_ENTITY_CREATION_SCOPE_MISSING");
        current.requireOpen();
    }

    public static NativeLimitedRegionEntities current(WorldGenLevel access) {
        NativeLimitedRegionEntities current = CURRENT.get();
        return current != null && current.access == access ? current : null;
    }

    public static void guardLiveInsertion(Entity entity) {
        NativeLimitedRegionEntities affected = CURRENT.get() == null ? owner(entity) : CURRENT.get();
        if (affected != null) {
            throw affected.reject("GENERATION_ENTITY_LIVE_INSERTION_FORBIDDEN " + entity.getUUID());
        }
    }

    private IllegalStateException reject(String code) {
        IllegalStateException problem = new IllegalStateException(code);
        if (failure == null) failure = problem;
        return problem;
    }

    /** Native hooks use this before a detached mutation or a suppressed world effect. */
    public static boolean guardMutation(Entity entity) {
        NativeLimitedRegionEntities owner = owner(entity);
        if (owner == null) return false;
        owner.requireOwner();
        if (CURRENT.get() != owner) throw owner.reject("GENERATION_ENTITY_NATIVE_SCOPE_MISSING");
        if (owner.serializing) throw owner.reject("GENERATION_ENTITY_MUTATION_DURING_SAVE");
        owner.requireOpen();
        owner.requireDetached(entity);
        return true;
    }

    public static boolean guardRelation(Entity entity, Entity other) {
        NativeLimitedRegionEntities owner = owner(entity);
        NativeLimitedRegionEntities otherOwner = other == null ? null : owner(other);
        if (owner == null && otherOwner == null) return false;
        NativeLimitedRegionEntities affected = owner == null ? otherOwner : owner;
        if (owner == null || (other != null && otherOwner != owner)) {
            throw affected.reject("GENERATION_ENTITY_FOREIGN_RELATION");
        }
        guardMutation(entity);
        if (other != null) {
            guardMutation(other);
        }
        return true;
    }

    private void requireDetached(Entity entity) {
        if (owner(entity) != this || entity.level() != access.getLevel()
                || !(entity instanceof NativeLimitedRegionEntityAccess owned)
                || owned.meldrite$generationLevelCallback() != EntityInLevelCallback.NULL
                || NativeEntityExtensions.state(entity).meldrite$isTracked()) {
            throw reject("GENERATION_ENTITY_LIVE_OR_FOREIGN_CALLBACK");
        }
        if (entity instanceof Player || entity instanceof FishingHook) {
            throw reject("GENERATION_ENTITY_LIVE_OWNER_TYPE_UNSUPPORTED");
        }
    }

    public static void guardRemoval(Entity entity) {
        if (!guardMutation(entity)) return;
        guardRelation(entity, entity.getVehicle());
        for (Entity passenger : List.copyOf(entity.getPassengers())) guardRelation(entity, passenger);
        if (entity instanceof Slime slime && slime.getSize() > 1 && slime.isDeadOrDying()) {
            throw owner(entity).reject("GENERATION_ENTITY_SLIME_SPLIT_UNSUPPORTED");
        }
    }

    /** Every node may enter the native writer once per complete serialization pass. */
    public static void claimSerialization(Entity entity) {
        NativeLimitedRegionEntities owner = owner(entity);
        if (owner == null) return;
        owner.requireOwner();
        owner.requireDetached(entity);
        if (CURRENT.get() != owner || !owner.serializing || owner.serializationNodes == null
                || owner.failure != null) {
            throw owner.reject("GENERATION_ENTITY_SERIALIZATION_SCOPE_MISSING_OR_FAILED");
        }
        Entry entry = owner.entries.get(entity);
        if (entry == null || entry.deleted || owner.serializationNodes.put(entity, Boolean.TRUE) != null) {
            throw owner.reject("GENERATION_ENTITY_REENTRANT_OR_UNSTAGED_SAVE");
        }
    }

    /** Records an observed codec failure so swallowed callback errors still prevent publication. */
    public static void failSerialization(String detail) {
        NativeLimitedRegionEntities current = CURRENT.get();
        if (current != null && current.serializing) {
            throw current.reject("GENERATION_ENTITY_CODEC_FAILED " + detail);
        }
    }

    public static void rejectOwnedCallback(Entity entity, String callback) {
        if (guardMutation(entity)) {
            throw owner(entity).reject("GENERATION_ENTITY_NATIVE_CALLBACK_UNSUPPORTED " + callback);
        }
    }

    private void requireOwner() {
        if (Thread.currentThread() != thread) throw new IllegalStateException("GENERATION_ENTITY_WRONG_THREAD");
        if (!active) throw new IllegalStateException("GENERATION_ENTITY_SESSION_CLOSED");
    }

    public void requireOpen() {
        requireOwner();
        if (serializing) throw reject("GENERATION_ENTITY_CALLBACK_DURING_SAVE");
        if (committing || committed) throw new IllegalStateException("GENERATION_ENTITY_SESSION_SEALED");
        if (failure != null) throw new IllegalStateException("GENERATION_ENTITY_SESSION_FAILED", failure);
    }

    public CraftWorld world() { requireOpen(); return world; }

    boolean containsPlacement(AABB box) {
        requireOpen();
        return Double.isFinite(box.minX) && Double.isFinite(box.minY) && Double.isFinite(box.minZ)
                && Double.isFinite(box.maxX) && Double.isFinite(box.maxY) && Double.isFinite(box.maxZ)
                && box.minX >= bounds.getMinX() && box.minY >= bounds.getMinY() && box.minZ >= bounds.getMinZ()
                && box.maxX <= bounds.getMaxX() && box.maxY <= bounds.getMaxY() && box.maxZ <= bounds.getMaxZ();
    }

    private Scope scope() { return new Scope(); }

    private final class Scope implements AutoCloseable {
        private final NativeLimitedRegionEntities previous = CURRENT.get();
        Scope() { requireOwner(); CURRENT.set(NativeLimitedRegionEntities.this); operations++; }
        @Override public void close() {
            operations--;
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    <T> T operation(java.util.function.Supplier<T> action) {
        requireOpen();
        try (Scope ignored = scope()) {
            T result = action.get();
            requireOpen();
            return result;
        } catch (RuntimeException | Error problem) {
            failure = problem;
            throw problem;
        }
    }

    private void ensureLoaded() {
        requireOpen();
        if (loading) throw new IllegalStateException("GENERATION_ENTITY_REENTRANT_LOAD");
        if (loaded) return;
        loading = true;
        try (Scope ignored = scope()) {
            synchronized (NativeLimitedRegionStorage.LOCK) {
                for (int x = ((int) bounds.getMinX()) >> 4; x <= (((int) bounds.getMaxX()) - 1) >> 4; x++) {
                    for (int z = ((int) bounds.getMinZ()) >> 4; z <= (((int) bounds.getMaxZ()) - 1) >> 4; z++) {
                        ChunkAccess candidate = access.getChunk(x, z, ChunkStatus.EMPTY, false);
                        if (NativeLimitedRegionLiveEntities.liveChunk(candidate) != null) {
                            if (liveContext == null) {
                                throw new IllegalStateException("GENERATION_ENTITY_LIVE_SNAPSHOT_SCOPE_MISSING " + x + " " + z);
                            }
                            chunks.put(candidate.getPos().toLong(), new Snapshot(candidate, candidate.getStatus(),
                                    liveContext.snapshot(candidate).tags()));
                            continue;
                        }
                        if (!(candidate instanceof ProtoChunk chunk)) {
                            throw new UnsupportedOperationException("GENERATION_ENTITY_UNKNOWN_CHUNK_STORAGE " + x + " " + z);
                        }
                        var storage = NativeLimitedRegionStorage.access(chunk);
                        if (storage.meldrite$entitiesDelivered()) throw new IllegalStateException("GENERATION_ENTITY_STORAGE_ALREADY_DELIVERED");
                        chunks.put(chunk.getPos().toLong(), new Snapshot(chunk, chunk.getStatus(),
                                NativeLimitedRegionStorage.copy(chunk.getEntities())));
                    }
                }
            }
            for (Snapshot snapshot : chunks.values()) {
                for (CompoundTag tag : snapshot.tags) {
                    Entity root = readNode(tag, 0);
                    roots.put(root, new OriginalRoot(snapshot, tag));
                    List<Entity> members = root.getSelfAndPassengers().toList();
                    boolean editable = members.stream().allMatch(this::inside);
                    for (Entity member : members) entries.get(member).editable = editable;
                }
            }
            for (var node : saveEntities().entrySet()) entries.get(node.getKey()).baseline = node.getValue();
            loaded = true;
        } catch (RuntimeException | Error problem) {
            failure = problem;
            throw problem;
        } finally {
            loading = false;
        }
    }

    private Entity readNode(CompoundTag tag, int depth) {
        if (depth > 128 || !tag.hasUUID("UUID") || !tag.contains("id", Tag.TAG_STRING)) {
            throw new IllegalStateException("GENERATION_ENTITY_INVALID_NBT_TREE");
        }
        CompoundTag node = tag.copy();
        node.remove("Passengers");
        Entity entity = EntityType.create(node.copy(), access.getLevel())
                .orElseThrow(() -> new IllegalStateException("GENERATION_ENTITY_NBT_DECODE_FAILED " + tag.getString("id")));
        if (!entity.getUUID().equals(tag.getUUID("UUID"))) throw new IllegalStateException("GENERATION_ENTITY_NBT_IDENTITY_CHANGED");
        Entry entry = register(entity, node);
        List<Entity> children = new ArrayList<>();
        if (tag.contains("Passengers")) {
            if (!(tag.get("Passengers") instanceof ListTag passengers)
                    || (!passengers.isEmpty() && passengers.getElementType() != Tag.TAG_COMPOUND)) {
                throw new IllegalStateException("GENERATION_ENTITY_INVALID_PASSENGER_NBT");
            }
            for (int index = 0; index < passengers.size(); index++) {
                Entity passenger = readNode(passengers.getCompound(index), depth + 1);
                if (!passenger.startRiding(entity, true) || passenger.getVehicle() != entity) {
                    throw new IllegalStateException("GENERATION_ENTITY_PASSENGER_RESTORE_REJECTED");
                }
                entries.get(passenger).originalVehicle = entity;
                children.add(passenger);
            }
        }
        if (!entity.getPassengers().equals(children)) {
            throw new IllegalStateException("GENERATION_ENTITY_PASSENGER_RESTORE_CHANGED");
        }
        entry.originalPassengers = List.copyOf(children);
        entry.originalEmptyPassengers = tag.contains("Passengers") && children.isEmpty();
        return entity;
    }

    private Entry register(Entity entity, CompoundTag original) {
        if (owner(entity) != this || entity.level() != access.getLevel()) {
            throw new IllegalStateException("GENERATION_ENTITY_OWNERSHIP_MIXIN_MISSING_OR_FOREIGN");
        }
        requireDetached(entity);
        Entry existing = entries.get(entity);
        if (existing != null) return existing;
        if (identities.containsKey(entity.getUUID())) throw new IllegalStateException("GENERATION_ENTITY_DUPLICATE_UUID " + entity.getUUID());
        Entry entry = new Entry(this, entity, original);
        entries.put(entity, entry);
        identities.put(entry.uuid, entry);
        return entry;
    }

    private void requireIdentity(Entry entry) {
        requireDetached(entry.entity);
        if (owner(entry.entity) != this || entry.entity.level() != access.getLevel()
                || !entry.uuid.equals(entry.entity.getUUID()) || entries.get(entry.entity) != entry
                || identities.get(entry.uuid) != entry
                || entry.entity.getId() != entry.delegate.identity().nativeId()) {
            throw new IllegalStateException("GENERATION_ENTITY_IDENTITY_CHANGED " + entry.uuid);
        }
    }

    private Map<Entity, Relation> snapshotGraph() {
        Map<Entity, Relation> graph = new IdentityHashMap<>();
        for (Entry entry : entries.values()) {
            requireIdentity(entry);
            Entity entity = entry.entity;
            if (!entry.deleted && (entity.isRemoved() || NativeLimitedRegionEntityPlatform.spawnCancelled(entity))) {
                throw new IllegalStateException("GENERATION_ENTITY_REMOVED_OR_CANCELLED " + entry.uuid);
            }
            Entity vehicle = entity.getVehicle();
            if (vehicle != null) {
                Entry parent = entries.get(vehicle);
                if (parent == null || parent.deleted != entry.deleted || !vehicle.getPassengers().contains(entity)) {
                    throw new IllegalStateException("GENERATION_ENTITY_INVALID_VEHICLE");
                }
            }
            List<Entity> passengers = List.copyOf(entity.getPassengers());
            var unique = new IdentityHashMap<Entity, Boolean>();
            for (Entity passenger : passengers) {
                Entry child = entries.get(passenger);
                if (unique.put(passenger, Boolean.TRUE) != null || child == null
                        || child.deleted != entry.deleted || passenger.getVehicle() != entity) {
                    throw new IllegalStateException("GENERATION_ENTITY_INVALID_PASSENGER");
                }
            }
            if (!entry.deleted && entry.editable && !inside(entity)) {
                throw new IllegalStateException("GENERATION_ENTITY_MOVED_OUTSIDE_REGION");
            }
            if (!entry.editable && (entry.originalVehicle != vehicle
                    || !Objects.equals(entry.originalPassengers, passengers))) {
                throw new IllegalStateException("GENERATION_ENTITY_BOUNDARY_TREE_CHANGED");
            }
            graph.put(entity, new Relation(vehicle, passengers, entity.getX(), entity.getY(), entity.getZ(),
                    entity.getYRot(), entity.getXRot(), entry.deleted, entry.revision));
        }
        return graph;
    }

    private void requireGraph(Map<Entity, Relation> expected) {
        Map<Entity, Relation> current = snapshotGraph();
        if (expected.size() != current.size()) {
            throw new IllegalStateException("GENERATION_ENTITY_CHANGED_DURING_CALLBACK");
        }
        for (var node : expected.entrySet()) {
            if (!Objects.equals(node.getValue(), current.get(node.getKey()))) {
                throw new IllegalStateException("GENERATION_ENTITY_CHANGED_DURING_CALLBACK");
            }
        }
    }

    private boolean inside(Entity entity) {
        return Double.isFinite(entity.getX()) && Double.isFinite(entity.getY()) && Double.isFinite(entity.getZ())
                && bounds.contains(entity.getX(), entity.getY(), entity.getZ());
    }

    private void requirePosition(Location position) {
        Objects.requireNonNull(position, "position").checkFinite();
        if (position.getWorld() != world || !bounds.contains(position.getX(), position.getY(), position.getZ())) {
            throw new IllegalArgumentException("GENERATION_ENTITY_LOCATION_OUTSIDE_REGION");
        }
    }

    public boolean stage(Entity entity) {
        requireOpen();
        if (loading) throw new IllegalStateException("GENERATION_ENTITY_INSERTION_DURING_DECODE");
        if (!loaded) throw new IllegalStateException("GENERATION_ENTITY_CREATION_SCOPE_MISSING");
        return operation(() -> {
            if (entity.getVehicle() != null) throw new IllegalArgumentException("GENERATION_ENTITY_STAGE_REQUIRES_ROOT");
            List<Entity> tree = new ArrayList<>();
            collectStaged(entity, null, tree, new IdentityHashMap<>(), 0);
            boolean cancelled = tree.stream().anyMatch(NativeLimitedRegionEntityPlatform::spawnCancelled);
            for (Entity member : tree) register(member, null);
            if (cancelled) {
                for (Entity member : tree) {
                    Entry entry = entries.get(member);
                    if (entry.original != null) throw new IllegalStateException("GENERATION_ENTITY_EXISTING_TREE_CANCELLED");
                    entry.deleted = true;
                    entry.revision++;
                }
            }
            snapshotGraph();
            return !entries.get(entity).deleted;
        });
    }

    private void collectStaged(Entity entity, Entity vehicle, List<Entity> tree,
            Map<Entity, Boolean> visited, int depth) {
        if (depth > 128 || visited.put(entity, Boolean.TRUE) != null || owner(entity) != this
                || entity.level() != access.getLevel() || entity.getVehicle() != vehicle || !inside(entity)
                || entity.isRemoved()) {
            throw new IllegalArgumentException("GENERATION_ENTITY_INVALID_STAGED_TREE");
        }
        tree.add(entity);
        for (Entity passenger : List.copyOf(entity.getPassengers())) {
            collectStaged(passenger, entity, tree, visited, depth + 1);
        }
    }

    public <T extends org.bukkit.entity.Entity> T spawn(Location location, org.bukkit.entity.EntityType type,
            Class<T> requested, boolean randomize, Consumer<T> consumer, SpawnReason reason) {
        requirePosition(location);
        Objects.requireNonNull(requested, "requested");
        Objects.requireNonNull(reason, "reason");
        NativeEntitySpawner.validateType(type);
        ensureLoaded();
        return operation(() -> {
            Entity entity = NativeEntitySpawner.createInRegion(access, location, type, requested, randomize);
            register(entity, null);
            ((EntitySpawnReasonAccess) entity).meldrite$spawnReason(reason);
            if (randomize && entity instanceof Mob mob) {
                NativeMobInitialization.finalizeSpawn(mob, access, access.getCurrentDifficultyAt(entity.blockPosition()),
                        MobSpawnType.COMMAND, null, null);
            }
            // Finalisation can create a vehicle and add it through WorldGenRegion.
            Entity root = entity.getRootVehicle();
            stage(root);
            Entry entry = entries.get(entity);
            T api = requested.cast(view(entry));
            if (consumer != null) consumer.accept(api);
            snapshotGraph();
            return api;
        });
    }

    public List<org.bukkit.entity.Entity> entities() {
        ensureLoaded();
        snapshotGraph();
        List<org.bukkit.entity.Entity> result = new ArrayList<>();
        for (Entry entry : List.copyOf(entries.values())) {
            if (!entry.deleted && !entry.entity.isRemoved() && inside(entry.entity)) result.add(view(entry));
        }
        requireOpen();
        return result;
    }

    public List<Entity> query(Entity except, AABB box, Predicate<? super Entity> predicate) {
        ensureLoaded();
        return operation(() -> queryLoaded(except, box, predicate));
    }

    private List<Entity> queryLoaded(Entity except, AABB box, Predicate<? super Entity> predicate) {
        Map<Entity, Relation> graph = snapshotGraph();
        if (!bounds.contains(new BoundingBox(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ))) {
            throw new IllegalArgumentException("GENERATION_ENTITY_QUERY_OUTSIDE_REGION");
        }
        List<Entity> result = new ArrayList<>();
        for (Entry entry : List.copyOf(entries.values())) {
            Entity entity = entry.entity;
            if (!entry.deleted && !entity.isRemoved() && entity != except && inside(entity)
                    && entity.getBoundingBox().intersects(box) && predicate.test(entity)) result.add(entity);
        }
        requireOpen();
        requireGraph(graph);
        return result;
    }

    public CraftEntity facade(Entity entity) {
        requireOpen();
        if (loading) throw new IllegalStateException("GENERATION_ENTITY_FACADE_DURING_DECODE");
        Entry entry = entries.get(entity);
        if (entry == null) throw new IllegalStateException("GENERATION_ENTITY_NOT_STAGED");
        requireIdentity(entry);
        if (entry.facade == null) {
            Construction previous = CONSTRUCTION.get();
            CONSTRUCTION.set(new Construction(entity, entry.delegate));
            try { entry.facade = NativeEntityExtensions.generationFacade(entity, entry.delegate); }
            finally {
                if (previous == null) CONSTRUCTION.remove(); else CONSTRUCTION.set(previous);
            }
        }
        return entry.facade;
    }

    org.bukkit.entity.Entity view(Entry entry) {
        entry.readable();
        if (entry.view == null) entry.view = NativeLimitedRegionEntityView.create(entry, facade(entry.entity));
        return entry.view;
    }

    Entry member(org.bukkit.entity.Entity api) {
        Entry entry = NativeLimitedRegionEntityView.entry(api);
        if (entry == null || entry.session != this) throw new IllegalArgumentException("GENERATION_ENTITY_FOREIGN_FACADE");
        entry.writable();
        return entry;
    }

    org.bukkit.entity.Entity related(Entity entity) {
        if (entity == null) return null;
        Entry entry = entries.get(entity);
        if (entry == null || entry.deleted || !inside(entity)) throw new UnsupportedOperationException("GENERATION_ENTITY_RELATION_OUTSIDE_REGION");
        return view(entry);
    }

    boolean survives(net.minecraft.world.entity.decoration.HangingEntity entity) {
        Entry entry = entries.get(entity);
        if (entry == null) throw new IllegalStateException("GENERATION_ENTITY_NOT_STAGED");
        entry.writable();
        return NativeLimitedRegionHangingPlacement.survives(access, entity);
    }

    void remove(Entry entry) {
        entry.writable();
        operation(() -> {
            snapshotGraph();
            for (Entity member : entry.entity.getSelfAndPassengers().toList()) entries.get(member).writable();
            Entity vehicle = entry.entity.getVehicle();
            if (vehicle != null) entries.get(vehicle).writable();
            guardRemoval(entry.entity);
            entry.entity.discard();
            if (!entry.entity.isRemoved() || entry.entity.getVehicle() != null || entry.entity.isVehicle()) {
                throw new IllegalStateException("GENERATION_ENTITY_REMOVAL_OR_DISMOUNT_REJECTED");
            }
            entry.deleted = true;
            entry.revision++;
            snapshotGraph();
            return null;
        });
    }

    boolean move(Entry entry, Location position) {
        entry.writable();
        requirePosition(position);
        if (entry.entity.isVehicle() || entry.entity.isPassenger()) {
            throw new UnsupportedOperationException("GENERATION_ENTITY_MOVE_REQUIRES_UNMOUNTED_ENTITY");
        }
        return operation(() -> {
            long revision = entry.revision;
            entry.entity.moveTo(position.getX(), position.getY(), position.getZ(), position.getYaw(), position.getPitch());
            entry.writable();
            if (entry.revision != revision || entry.entity.isVehicle() || entry.entity.isPassenger()) {
                throw new IllegalStateException("GENERATION_ENTITY_CHANGED_DURING_MOVE");
            }
            entry.revision++;
            snapshotGraph();
            return true;
        });
    }

    public void commit() {
        requireOpen();
        if (operations != 0 || loading) throw new IllegalStateException("GENERATION_ENTITY_REENTRANT_COMMIT");
        if (!loaded) { committed = true; return; }
        committing = true;
        try (Scope ignored = scope()) {
            Map<Entity, Relation> graph = snapshotGraph();
            Map<Entity, CompoundTag> saved = saveEntities();
            Map<Snapshot, List<CompoundTag>> plan = new LinkedHashMap<>();
            for (Snapshot snapshot : chunks.values()) plan.put(snapshot, new ArrayList<>());
            Map<Entity, Boolean> visited = new IdentityHashMap<>();
            for (Entry entry : List.copyOf(entries.values())) {
                if (entry.deleted) continue;
                if (entry.entity.getVehicle() != null) continue;
                requireGraph(graph);
                CompoundTag serialized = serialize(entry, saved, visited, 0);
                OriginalRoot original = roots.get(entry.entity);
                Snapshot target;
                if (original != null && original.tag.equals(serialized)) {
                    target = original.source;
                } else {
                    if (!inside(entry.entity)) throw new IllegalStateException("GENERATION_ENTITY_COMMIT_OUTSIDE_REGION");
                    target = chunks.get(net.minecraft.world.level.ChunkPos.asLong(entry.entity.blockPosition().getX() >> 4,
                            entry.entity.blockPosition().getZ() >> 4));
                    if (target == null) throw new IllegalStateException("GENERATION_ENTITY_TARGET_CHUNK_MISSING");
                }
                plan.get(target).add(serialized);
            }
            for (Entry entry : entries.values()) {
                if (!entry.deleted && !visited.containsKey(entry.entity)) {
                    throw new IllegalStateException("GENERATION_ENTITY_UNREACHABLE_OR_CYCLIC_GRAPH");
                }
            }
            requireGraph(graph);
            WorldGenLevel sourceAccess = access;
            List<Snapshot> sources = List.copyOf(chunks.values());
            List<Publication> publications = new ArrayList<>();
            synchronized (NativeLimitedRegionStorage.LOCK) {
                validateStorage(sourceAccess, sources, liveContext);
                for (var change : plan.entrySet()) {
                    ChunkAccess candidate = change.getKey().chunk;
                    if (NativeLimitedRegionLiveEntities.liveChunk(candidate) == null
                            && !change.getKey().tags.equals(change.getValue())) {
                        ProtoChunk chunk = (ProtoChunk) candidate;
                        publications.add(new Publication(change.getKey(), NativeLimitedRegionStorage.access(chunk),
                                chunk.getEntities(), change.getValue()));
                    }
                }
                if (failure != null) throw new IllegalStateException("GENERATION_ENTITY_SESSION_FAILED", failure);
                if (liveContext != null) {
                    Map<ChunkAccess, List<CompoundTag>> replacement = new LinkedHashMap<>();
                    plan.forEach((source, tags) -> replacement.put(source.chunk, tags));
                    // This closure owns frozen storage data and survives the worker's region lease.
                    NativeLimitedRegionLiveEntities.Context context = liveContext;
                    List<Publication> prepared = List.copyOf(publications);
                    context.stage(replacement, () -> publishStorage(sourceAccess, sources, context, prepared, null));
                } else {
                    publishStorage(sourceAccess, sources, null, publications, () -> requireGraph(graph));
                }
            }
            committed = true;
        } catch (RuntimeException | Error problem) {
            failure = problem;
            throw problem;
        } finally {
            committing = false;
        }
    }

    private static void validateStorage(WorldGenLevel access, List<Snapshot> sources,
            NativeLimitedRegionLiveEntities.Context live) {
        for (Snapshot snapshot : sources) {
            ChunkAccess candidate = snapshot.chunk;
            if (NativeLimitedRegionLiveEntities.liveChunk(candidate) != null) {
                if (live == null) throw new IllegalStateException("GENERATION_ENTITY_LIVE_SNAPSHOT_SCOPE_MISSING");
                live.snapshot(candidate);
                continue;
            }
            ProtoChunk chunk = (ProtoChunk) candidate;
            if (access.getChunk(chunk.getPos().x, chunk.getPos().z, ChunkStatus.EMPTY, false) != chunk
                    || (chunk.getStatus() != snapshot.status && (live == null || !live.centerStatus(chunk, snapshot.status)))
                    || NativeLimitedRegionStorage.access(chunk).meldrite$entitiesDelivered()
                    || !chunk.getEntities().equals(snapshot.tags)) {
                throw new IllegalStateException("GENERATION_ENTITY_STORAGE_CONFLICT " + chunk.getPos());
            }
        }
    }

    private static void publishStorage(WorldGenLevel access, List<Snapshot> sources,
            NativeLimitedRegionLiveEntities.Context live, List<Publication> publications, Runnable validateEntities) {
        synchronized (NativeLimitedRegionStorage.LOCK) {
            validateStorage(access, sources, live);
            // Complete all native dirty callbacks before exchanging any entity list.
            for (Publication publication : publications) publication.source.chunk.setUnsaved(true);
            if (validateEntities != null) validateEntities.run();
            validateStorage(access, sources, live);
            for (Publication publication : publications) {
                ProtoChunk chunk = (ProtoChunk) publication.source.chunk;
                if (chunk.getEntities() != publication.original || !chunk.isUnsaved()) {
                    throw new IllegalStateException("GENERATION_ENTITY_STORAGE_CHANGED_AFTER_DIRTY " + chunk.getPos());
                }
            }
            publishEntities(publications);
        }
    }

    private static void publishEntities(List<Publication> publications) {
        int touched = 0;
        try {
            for (Publication publication : publications) {
                touched++;
                // The owned access implementation only assigns the already prepared list reference.
                publication.storage.meldrite$replaceGenerationEntities(publication.replacement);
            }
        } catch (RuntimeException | Error problem) {
            for (int index = touched - 1; index >= 0; index--) {
                Publication publication = publications.get(index);
                try {
                    ProtoChunk chunk = (ProtoChunk) publication.source.chunk;
                    List<CompoundTag> current = chunk.getEntities();
                    if (current == publication.original) continue;
                    if (current != publication.replacement
                            || !publication.original.equals(publication.source.tags)) {
                        throw new IllegalStateException("GENERATION_ENTITY_STORAGE_ROLLBACK_CONFLICT "
                                + publication.source.chunk.getPos());
                    }
                    publication.storage.meldrite$replaceGenerationEntities(publication.original);
                    if (chunk.getEntities() != publication.original) {
                        throw new IllegalStateException("GENERATION_ENTITY_STORAGE_ROLLBACK_REJECTED "
                                + publication.source.chunk.getPos());
                    }
                } catch (RuntimeException | Error rollback) {
                    if (rollback != problem) problem.addSuppressed(rollback);
                }
            }
            // Extra dirty flags deliberately survive rollback. Clearing them could hide concurrent changes.
            throw problem;
        }
    }

    private Map<Entity, CompoundTag> saveEntities() {
        if (serializing) throw reject("GENERATION_ENTITY_REENTRANT_SERIALIZATION");
        Map<Entity, Relation> graph = snapshotGraph();
        serializing = true;
        try {
            Map<Entity, CompoundTag> saved = savePass(graph);
            // Compare complete passes to detect observable changes across roots.
            Map<Entity, CompoundTag> confirmed = savePass(graph);
            if (saved.size() != confirmed.size()) throw reject("GENERATION_ENTITY_UNSTABLE_SERIALIZATION");
            for (var node : saved.entrySet()) {
                if (!node.getValue().equals(confirmed.get(node.getKey()))) {
                    throw reject("GENERATION_ENTITY_UNSTABLE_SERIALIZATION " + node.getKey().getUUID());
                }
            }
            return saved;
        } finally {
            serializationNodes = null;
            serializing = false;
        }
    }

    private Map<Entity, CompoundTag> savePass(Map<Entity, Relation> graph) {
        serializationNodes = new IdentityHashMap<>();
        Map<Entity, CompoundTag> saved = new IdentityHashMap<>();
        for (Entry entry : List.copyOf(entries.values())) {
            if (entry.deleted || entry.entity.getVehicle() != null) continue;
            saved.putAll(NativeLimitedRegionEntityNbt.saveTree(entry.entity));
            if (failure != null) throw new IllegalStateException("GENERATION_ENTITY_SESSION_FAILED", failure);
            requireGraph(graph);
        }
        if (saved.size() != serializationNodes.size()) {
            throw reject("GENERATION_ENTITY_SERIALIZATION_HOOK_MISSING_OR_INCOMPLETE");
        }
        return saved;
    }

    private CompoundTag serialize(Entry entry, Map<Entity, CompoundTag> saved, Map<Entity, Boolean> visited, int depth) {
        Entity entity = entry.entity;
        if (depth > 128 || visited.put(entity, Boolean.TRUE) != null || owner(entity) != this
                || !entry.uuid.equals(entity.getUUID()) || entity.level() != access.getLevel()) {
            throw new IllegalStateException("GENERATION_ENTITY_INVALID_COMMIT_GRAPH");
        }
        CompoundTag current = saved.get(entity);
        if (current == null) throw new IllegalStateException("GENERATION_ENTITY_UNSERIALIZED_PASSENGER");
        if (entry.original != null && !entry.editable && !current.equals(entry.baseline)) {
            throw new IllegalStateException("GENERATION_ENTITY_BOUNDARY_TREE_CHANGED");
        }
        CompoundTag result = entry.original == null ? current.copy()
                : NativeLimitedRegionEntityNbt.merge(entry.original, entry.baseline, current);
        ListTag passengers = new ListTag();
        for (Entity passenger : entity.getPassengers()) {
            Entry child = entries.get(passenger);
            if (child == null || child.deleted || child.entity.isRemoved()) {
                throw new IllegalStateException("GENERATION_ENTITY_UNSTAGED_PASSENGER");
            }
            if (passenger.getVehicle() != entity) throw new IllegalStateException("GENERATION_ENTITY_PASSENGER_BACKLINK_CHANGED");
            passengers.add(serialize(child, saved, visited, depth + 1));
        }
        if (!passengers.isEmpty() || entry.originalEmptyPassengers) result.put("Passengers", passengers);
        return result;
    }

    @Override public void close() {
        requireOwner();
        if (operations != 0) throw new IllegalStateException("GENERATION_ENTITY_CLOSE_DURING_OPERATION");
        active = false;
        for (Entry entry : entries.values()) {
            entry.original = null;
            entry.baseline = null;
            entry.originalVehicle = null;
            entry.originalPassengers = null;
        }
        roots.clear();
        entries.clear();
        identities.clear();
        chunks.clear();
        access = null;
    }

    private final class RegionEntityPort implements EntityPort {
        private Entry resolve(EntityHandle handle) {
            requireOpen();
            Entry entry = identities.get(handle.uuid());
            if (entry == null || !entry.delegate.identity().handle().equals(handle)) {
                throw new IllegalStateException("GENERATION_ENTITY_STALE_HANDLE");
            }
            requireIdentity(entry);
            return entry;
        }
        @Override public boolean isValid(EntityHandle handle) {
            Entry entry = resolve(handle);
            return !entry.deleted && !entry.entity.isRemoved();
        }
        @Override public void remove(EntityHandle handle) { NativeLimitedRegionEntities.this.remove(resolve(handle)); }
        @Override public EntityPosition position(EntityHandle handle) {
            Entity entity = resolve(handle).entity;
            return new EntityPosition(key, entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), entity.getXRot());
        }
        @Override public ResourceKey type(EntityHandle handle) {
            var id = EntityType.getKey(resolve(handle).entity.getType());
            return new ResourceKey("minecraft", "entity_type", id.getNamespace(), id.getPath());
        }
        @Override public boolean teleport(EntityHandle handle, EntityPosition position) {
            if (!position.world().equals(key)) throw new IllegalArgumentException("GENERATION_ENTITY_CROSS_WORLD_MOVE");
            return move(resolve(handle), new Location(world, position.x(), position.y(), position.z(), position.yaw(), position.pitch()));
        }
    }
}
