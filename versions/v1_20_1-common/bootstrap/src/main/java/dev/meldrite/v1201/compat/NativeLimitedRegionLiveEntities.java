package dev.meldrite.v1201.compat;

import com.mojang.datafixers.util.Either;
import dev.meldrite.v1201.hook.ServerWorldPaperAccessMixin;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.function.Supplier;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.entity.EntityInLevelCallback;
import net.minecraft.world.level.entity.EntitySectionStorage;
import net.minecraft.world.level.entity.PersistentEntitySectionManager;

/** Main-thread snapshots and conflict-aware publication for already live generation neighbours. */
public final class NativeLimitedRegionLiveEntities {
    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();
    private static final Map<PersistentEntitySectionManager<?>, Throwable> FAILED_SAVES =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final Set<PersistentEntitySectionManager<?>> COMMITTING =
            Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    private NativeLimitedRegionLiveEntities() { }

    public static void requireEntitySave(PersistentEntitySectionManager<?> manager) {
        if (COMMITTING.contains(manager)) {
            throw new IllegalStateException("GENERATION_ENTITY_LIVE_SAVE_DURING_COMMIT");
        }
        requireHealthy(manager);
    }

    private static void requireHealthy(PersistentEntitySectionManager<?> manager) {
        Throwable failure = FAILED_SAVES.get(manager);
        if (failure != null) throw new IllegalStateException("GENERATION_ENTITY_LIVE_RECOVERY_REQUIRED", failure);
    }

    static LevelChunk liveChunk(ChunkAccess chunk) {
        if (chunk instanceof ImposterProtoChunk imposter) return imposter.getWrapped();
        return chunk instanceof LevelChunk full ? full : null;
    }

    static Context current(ServerLevel level) {
        Context context = CURRENT.get();
        if (context != null && context.level != level) {
            throw new IllegalStateException("GENERATION_ENTITY_LIVE_FOREIGN_WORLD");
        }
        return context;
    }

    public static CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> generate(
            ChunkStatus status, ServerLevel level, List<ChunkAccess> dependencies, Executor worker,
            Executor primary, Supplier<CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>>> original) {
        if (status != ChunkStatus.FEATURES || !NativeBlockPopulation.hasRegionPopulators(level)) return original.get();
        ChunkAccess center = dependencies.get(dependencies.size() / 2);
        List<ChunkAccess> neighbours = new ArrayList<>(9);
        boolean hasLive = false;
        for (ChunkAccess chunk : dependencies) {
            if (Math.abs((long) chunk.getPos().x - center.getPos().x) > 1
                    || Math.abs((long) chunk.getPos().z - center.getPos().z) > 1) continue;
            neighbours.add(chunk);
            hasLive |= liveChunk(chunk) != null;
        }
        if (!hasLive) return original.get();
        // This executor is pumped by ChunkMap's managedBlock loop when the server waits for generation.
        return CompletableFuture.supplyAsync(() -> new Context(level, center, neighbours), primary)
                .thenComposeAsync(context -> {
                    Context previous = CURRENT.get();
                    CURRENT.set(context);
                    CompletableFuture<Either<ChunkAccess, ChunkHolder.ChunkLoadingFailure>> generated;
                    try {
                        generated = Objects.requireNonNull(original.get(), "generation future");
                    } catch (RuntimeException | Error problem) {
                        context.clear();
                        throw problem;
                    } finally {
                        if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
                    }
                    return generated.thenApplyAsync(result -> {
                        if (result.left().isPresent()) context.commit();
                        return result;
                    }, primary).whenComplete((result, problem) -> context.clear());
                }, worker);
    }

    static final class LiveChunk {
        final LevelChunk chunk;
        final List<CompoundTag> tags = new ArrayList<>();
        NativeLimitedRegionHangingPlacement.TerrainSnapshot terrain;
        RuntimeException terrainFailure;
        RuntimeException failure;
        boolean terrainRead;

        LiveChunk(LevelChunk chunk) {
            this.chunk = chunk;
            try {
                terrain = new NativeLimitedRegionHangingPlacement.TerrainSnapshot(chunk);
            } catch (RuntimeException problem) {
                terrainFailure = problem;
            }
        }

        NativeLimitedRegionHangingPlacement.TerrainSnapshot terrain() {
            if (terrainFailure != null) throw terrainFailure;
            terrainRead = true;
            return Objects.requireNonNull(terrain, "terrain snapshot");
        }

        List<CompoundTag> tags() {
            if (failure != null) throw failure;
            return NativeLimitedRegionStorage.copy(tags);
        }
    }

    private record Node(Entity entity, UUID uuid, int id, EntityType<?> type, CompoundTag tag,
            Entity vehicle, List<Entity> passengers) { }
    private record Desired(ChunkAccess chunk, CompoundTag tag, UUID vehicle, List<UUID> passengers) { }

    static final class Context {
        private final ServerLevel level;
        private final ChunkAccess center;
        private final PersistentEntitySectionManager<Entity> manager;
        private final EntitySectionStorage<?> sections;
        private final Map<Long, LiveChunk> chunks = new LinkedHashMap<>();
        private final Map<UUID, Node> nodes = new LinkedHashMap<>();
        private Map<ChunkAccess, List<CompoundTag>> replacement;
        private Runnable publish;
        private boolean committing;
        private boolean complete;

        Context(ServerLevel level, ChunkAccess center, List<ChunkAccess> dependencies) {
            this.level = level;
            this.center = center;
            this.manager = ((ServerWorldPaperAccessMixin) level).meldrite$entityManager();
            requirePrimary();
            requireEntitySave(manager);
            if (!(manager instanceof NativeEntitySectionAccess access)) {
                throw new IllegalStateException("GENERATION_ENTITY_SECTION_ACCESS_MIXIN_MISSING");
            }
            this.sections = access.meldrite$generationEntitySections();
            for (ChunkAccess dependency : dependencies) {
                LevelChunk full = liveChunk(dependency);
                if (full != null) chunks.put(full.getPos().toLong(), new LiveChunk(full));
            }
            capture();
        }

        private void requirePrimary() {
            if (!level.getServer().isSameThread()) throw new IllegalStateException("GENERATION_ENTITY_LIVE_WRONG_THREAD");
        }

        private boolean registered(Entity entity) {
            if (!manager.isLoaded(entity.getUUID())) return false;
            var section = sections.getSection(SectionPos.asLong(entity.blockPosition()));
            return section != null && section.getEntities().anyMatch(candidate -> candidate == entity);
        }

        private void capture() {
            Set<Entity> captured = Collections.newSetFromMap(new IdentityHashMap<>());
            for (LiveChunk source : chunks.values()) {
                try {
                    NativeLimitedRegionStorage.requireSerializable(source.chunk);
                    if (!manager.areEntitiesLoaded(source.chunk.getPos().toLong())) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_STORAGE_NOT_LOADED " + source.chunk.getPos());
                    }
                    List<Entity> entities;
                    try (var stream = sections.getExistingSectionsInChunk(source.chunk.getPos().toLong())) {
                        entities = stream.flatMap(section -> section.getEntities()).map(entity -> (Entity) entity).toList();
                    }
                    for (Entity entity : entities) {
                        Entity root = entity.getRootVehicle();
                        if (!captured.add(root)) continue;
                        List<Entity> members = root.getSelfAndPassengers().toList();
                        for (Entity member : members) {
                            if (member instanceof Player || member instanceof FishingHook) {
                                throw new UnsupportedOperationException("GENERATION_ENTITY_LIVE_OWNER_TYPE_UNSUPPORTED "
                                        + EntityType.getKey(member.getType()));
                            }
                            if (member.level() != level || member.isRemoved() || !registered(member)) {
                                throw new IllegalStateException("GENERATION_ENTITY_LIVE_SNAPSHOT_IDENTITY_CHANGED");
                            }
                        }
                        Map<Entity, CompoundTag> saved = NativeLimitedRegionEntityNbt.saveTree(root);
                        for (Entity member : members) {
                            Node node = new Node(member, member.getUUID(), member.getId(), member.getType(),
                                    Objects.requireNonNull(saved.get(member), "serialized entity").copy(),
                                    member.getVehicle(), List.copyOf(member.getPassengers()));
                            if (nodes.putIfAbsent(node.uuid, node) != null) {
                                throw new IllegalStateException("GENERATION_ENTITY_LIVE_DUPLICATE_UUID " + node.uuid);
                            }
                        }
                        LiveChunk owner = chunks.getOrDefault(root.chunkPosition().toLong(), source);
                        owner.tags.add(tree(root, saved));
                    }
                } catch (RuntimeException problem) {
                    // A population callback that never requests entities does not consume this snapshot.
                    source.failure = problem;
                }
            }
        }

        LiveChunk snapshot(ChunkAccess candidate) {
            LiveChunk snapshot = chunks.get(candidate.getPos().toLong());
            if (snapshot == null || snapshot.chunk != liveChunk(candidate) || complete) {
                throw new IllegalStateException("GENERATION_ENTITY_LIVE_SNAPSHOT_MISSING " + candidate.getPos());
            }
            return snapshot;
        }

        boolean centerStatus(ChunkAccess chunk, ChunkStatus before) {
            return chunk == center && before.getIndex() < ChunkStatus.FEATURES.getIndex()
                    && chunk.getStatus() == ChunkStatus.FEATURES;
        }

        void stage(Map<ChunkAccess, List<CompoundTag>> replacement, Runnable publish) {
            if (this.replacement != null || complete || committing) {
                throw new IllegalStateException("GENERATION_ENTITY_LIVE_REENTRANT_PUBLICATION");
            }
            Map<ChunkAccess, List<CompoundTag>> frozen = new LinkedHashMap<>();
            replacement.forEach((chunk, tags) -> frozen.put(chunk, NativeLimitedRegionStorage.copy(tags)));
            this.replacement = frozen;
            this.publish = Objects.requireNonNull(publish, "publish");
        }

        private void requireChunks() {
            requirePrimary();
            requireHealthy(manager);
            for (LiveChunk source : chunks.values()) {
                if (level.getChunkSource().getChunkNow(source.chunk.getPos().x, source.chunk.getPos().z) != source.chunk
                        || !manager.areEntitiesLoaded(source.chunk.getPos().toLong())) {
                    throw new IllegalStateException("GENERATION_ENTITY_LIVE_CHUNK_UNLOADED " + source.chunk.getPos());
                }
                NativeLimitedRegionStorage.requireSerializable(source.chunk);
                if (source.terrainRead) source.terrain.requireUnchanged(source.chunk);
            }
        }

        private Map<Entity, CompoundTag> observe() {
            Map<Entity, CompoundTag> saved = new IdentityHashMap<>();
            for (Node node : nodes.values()) {
                requireIdentity(node);
                if (node.entity.getVehicle() != node.vehicle || !sameEntities(node.entity.getPassengers(), node.passengers)) {
                    throw new IllegalStateException("GENERATION_ENTITY_LIVE_GRAPH_CONFLICT " + node.uuid);
                }
                if (node.vehicle == null) saved.putAll(NativeLimitedRegionEntityNbt.saveTree(node.entity));
            }
            if (saved.size() != nodes.size()) throw new IllegalStateException("GENERATION_ENTITY_LIVE_GRAPH_INCOMPLETE");
            return saved;
        }

        private void requireIdentity(Node node) {
            Entity entity = node.entity;
            if (entity.level() != level || entity.isRemoved() || entity.getId() != node.id
                    || entity.getType() != node.type || !entity.getUUID().equals(node.uuid) || !registered(entity)) {
                throw new IllegalStateException("GENERATION_ENTITY_LIVE_IDENTITY_CONFLICT " + node.uuid);
            }
        }

        private void commit() {
            requirePrimary();
            if (complete || committing) throw new IllegalStateException("GENERATION_ENTITY_LIVE_REENTRANT_COMMIT");
            if (replacement == null) { complete = true; return; }
            requireHealthy(manager);
            if (!COMMITTING.add(manager)) {
                throw new IllegalStateException("GENERATION_ENTITY_LIVE_REENTRANT_WORLD_COMMIT");
            }
            committing = true;
            List<Entity> created = new ArrayList<>();
            Map<Entity, CompoundTag> observed = Map.of();
            boolean mutated = false;
            try {
                requireChunks();
                Map<UUID, Desired> desired = new LinkedHashMap<>();
                for (var chunk : replacement.entrySet()) {
                    for (CompoundTag tag : chunk.getValue()) flatten(chunk.getKey(), tag, null, desired, 0);
                }
                if (!hasLiveChanges(desired)) {
                    publish.run();
                    complete = true;
                    return;
                }
                observed = observe();
                Map<UUID, Entity> live = new LinkedHashMap<>();
                Map<Entity, CompoundTag> updates = new LinkedHashMap<>();
                List<NativeLimitedRegionEntityNbt.HandoffNode> additions = new ArrayList<>();
                for (var entry : desired.entrySet()) {
                    Desired target = entry.getValue();
                    if (liveChunk(target.chunk) == null) continue;
                    UUID uuid = entry.getKey();
                    Node source = nodes.get(uuid);
                    if (source != null) {
                        if (!EntityType.getKey(source.type).toString().equals(target.tag.getString("id"))) {
                            throw new IllegalStateException("GENERATION_ENTITY_LIVE_TYPE_CHANGED " + uuid);
                        }
                        CompoundTag current = observed.get(source.entity);
                        CompoundTag merged = mergeConcurrent(source.tag, target.tag, current, uuid.toString());
                        if (!merged.equals(current)) updates.put(source.entity, merged);
                        live.put(uuid, source.entity);
                    } else {
                        if (manager.isLoaded(uuid)) throw new IllegalStateException("GENERATION_ENTITY_LIVE_UUID_CONFLICT " + uuid);
                        var decoded = NativeLimitedRegionEntityNbt.prepareHandoff(List.of(target.tag), level,
                                () -> EntityType.loadEntitiesRecursive(List.of(target.tag.copy()), level));
                        additions.addAll(decoded);
                        for (var node : decoded) created.add(node.entity());
                        live.put(uuid, decoded.get(0).entity());
                    }
                }
                for (Node source : nodes.values()) {
                    if (!live.containsKey(source.uuid) && !source.tag.equals(observed.get(source.entity))) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_REMOVAL_DATA_CONFLICT " + source.uuid);
                    }
                }
                requireChunks();
                // Codec constructors may call Mods. Nothing is published until their side effects are checked.
                if (!sameNbt(observed, observe())) throw new IllegalStateException("GENERATION_ENTITY_LIVE_DATA_CHANGED_DURING_DECODE");
                for (var addition : additions) {
                    addition.requirePending(level);
                    if (manager.isLoaded(addition.uuid())) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_UUID_CONFLICT " + addition.uuid());
                    }
                }
                mutated = true;
                detachChangedRelations(live, desired);
                for (Node source : nodes.values()) {
                    if (live.containsKey(source.uuid)) continue;
                    source.entity.discard();
                    if (!source.entity.isRemoved() || manager.isLoaded(source.uuid)) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_REMOVAL_REJECTED " + source.uuid);
                    }
                }
                for (var update : updates.entrySet()) {
                    loadNode(update.getKey(), update.getValue());
                    CompoundTag encoded = NativeLimitedRegionEntityNbt.saveTree(update.getKey()).get(update.getKey());
                    if (!update.getValue().equals(encoded)) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_UPDATE_REJECTED " + update.getKey().getUUID());
                    }
                }
                mount(live, desired);
                for (var addition : additions) {
                    Entity entity = addition.entity();
                    if (entity.level() != level || entity.isRemoved() || entity.getId() != addition.id()
                            || entity.getType() != addition.type() || !entity.getUUID().equals(addition.uuid())
                            || ((NativeLimitedRegionEntityAccess) entity).meldrite$generationLevelCallback() != EntityInLevelCallback.NULL) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_PENDING_IDENTITY_CHANGED " + addition.uuid());
                    }
                    if (!level.addFreshEntity(entity) || entity.isRemoved() || !registered(entity)) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_INSERTION_REJECTED " + entity.getUUID());
                    }
                }
                for (var entry : live.entrySet()) {
                    Entity entity = entry.getValue();
                    if (entity.isRemoved() || !registered(entity)) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_COMMIT_IDENTITY_CHANGED " + entry.getKey());
                    }
                    requireRelation(entity, desired.get(entry.getKey()), live);
                    requirePosition(entity);
                }
                requireChunks();
                // The independent ProtoChunk plan performs compare-and-publish under the shared storage lock.
                publish.run();
                complete = true;
            } catch (RuntimeException | Error problem) {
                if (!mutated && !observed.isEmpty()) {
                    try {
                        mutated = !sameNbt(observed, observe());
                    } catch (RuntimeException | Error changed) {
                        mutated = true;
                        suppress(problem, changed);
                    }
                }
                if (mutated) recover(observed, created, problem);
                throw problem;
            } finally {
                committing = false;
                COMMITTING.remove(manager);
            }
        }

        private boolean hasLiveChanges(Map<UUID, Desired> desired) {
            for (Node source : nodes.values()) {
                Desired target = desired.get(source.uuid);
                if (target == null || liveChunk(target.chunk) == null || !source.tag.equals(target.tag)
                        || !Objects.equals(source.vehicle == null ? null : source.vehicle.getUUID(), target.vehicle)
                        || !source.passengers.stream().map(Entity::getUUID).toList().equals(target.passengers)) return true;
            }
            return desired.entrySet().stream().anyMatch(entry -> liveChunk(entry.getValue().chunk) != null
                    && !nodes.containsKey(entry.getKey()));
        }

        private void detachChangedRelations(Map<UUID, Entity> live, Map<UUID, Desired> desired) {
            for (Node source : nodes.values()) {
                Entity entity = source.entity;
                Entity vehicle = entity.getVehicle();
                if (vehicle == null) continue;
                Desired target = desired.get(source.uuid);
                Entity expected = live.containsKey(source.uuid) && target.vehicle != null ? live.get(target.vehicle) : null;
                Desired parent = desired.get(vehicle.getUUID());
                boolean sameOrder = parent != null && live.get(vehicle.getUUID()) == vehicle
                        && vehicle.getPassengers().stream().map(Entity::getUUID).toList().equals(parent.passengers);
                if (vehicle != expected || !sameOrder) {
                    entity.stopRiding();
                    if (entity.getVehicle() != null) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_DISMOUNT_REJECTED " + source.uuid);
                    }
                }
            }
        }

        private static void mount(Map<UUID, Entity> live, Map<UUID, Desired> desired) {
            for (var entry : live.entrySet()) {
                Entity vehicle = entry.getValue();
                List<UUID> expected = desired.get(entry.getKey()).passengers;
                for (UUID uuid : expected) {
                    Entity passenger = Objects.requireNonNull(live.get(uuid), "live passenger");
                    if (passenger.getVehicle() != vehicle && !passenger.startRiding(vehicle, true)) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_MOUNT_REJECTED " + uuid);
                    }
                }
                requireRelation(vehicle, desired.get(entry.getKey()), live);
            }
        }

        private static void requireRelation(Entity entity, Desired target, Map<UUID, Entity> live) {
            Entity vehicle = target.vehicle == null ? null : live.get(target.vehicle);
            if (entity.getVehicle() != vehicle
                    || !sameEntities(entity.getPassengers(), target.passengers.stream().map(live::get).toList())) {
                throw new IllegalStateException("GENERATION_ENTITY_LIVE_GRAPH_CHANGED " + entity.getUUID());
            }
        }

        private void requirePosition(Entity entity) {
            if (!Double.isFinite(entity.getX()) || !Double.isFinite(entity.getY()) || !Double.isFinite(entity.getZ())) {
                throw new IllegalStateException("GENERATION_ENTITY_LIVE_NONFINITE_POSITION");
            }
            LiveChunk chunk = chunks.get(entity.chunkPosition().toLong());
            if (chunk == null) throw new IllegalStateException("GENERATION_ENTITY_LIVE_MOVED_OUTSIDE_LIVE_REGION " + entity.getUUID());
        }

        private void recover(Map<Entity, CompoundTag> observed, List<Entity> inserted, Throwable problem) {
            boolean recovered = true;
            for (int index = inserted.size() - 1; index >= 0; index--) {
                Entity entity = inserted.get(index);
                try {
                    entity.stopRiding();
                    entity.discard();
                    if (manager.isLoaded(entity.getUUID())) throw new IllegalStateException("GENERATION_ENTITY_LIVE_INSERTION_ROLLBACK_REJECTED");
                } catch (RuntimeException | Error rollback) {
                    recovered = false;
                    suppress(problem, rollback);
                }
            }
            for (Node node : nodes.values()) {
                try {
                    Entity entity = node.entity;
                    if (manager.isLoaded(node.uuid) && !registered(entity)) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_ROLLBACK_UUID_CONFLICT " + node.uuid);
                    }
                    entity.stopRiding();
                    if (entity.getVehicle() != null) throw new IllegalStateException("GENERATION_ENTITY_LIVE_ROLLBACK_DISMOUNT_REJECTED");
                    if (entity.isRemoved()) NativeLimitedRegionEntityPlatform.revive(entity);
                    if (!registered(entity)) entity.setLevelCallback(EntityInLevelCallback.NULL);
                    loadNode(entity, Objects.requireNonNull(observed.get(entity), "rollback entity NBT"));
                } catch (RuntimeException | Error rollback) {
                    recovered = false;
                    suppress(problem, rollback);
                }
            }
            for (Node node : nodes.values()) {
                try {
                    for (Entity passenger : node.passengers) {
                        if (passenger.getVehicle() != node.entity && !passenger.startRiding(node.entity, true)) {
                            throw new IllegalStateException("GENERATION_ENTITY_LIVE_ROLLBACK_MOUNT_REJECTED");
                        }
                    }
                } catch (RuntimeException | Error rollback) {
                    recovered = false;
                    suppress(problem, rollback);
                }
            }
            for (Node node : nodes.values()) {
                try {
                    if (!registered(node.entity) && !level.addFreshEntity(node.entity)) {
                        throw new IllegalStateException("GENERATION_ENTITY_LIVE_REMOVAL_ROLLBACK_REJECTED");
                    }
                } catch (RuntimeException | Error rollback) {
                    recovered = false;
                    suppress(problem, rollback);
                }
            }
            try {
                if (!sameNbt(observed, observe())) throw new IllegalStateException("GENERATION_ENTITY_LIVE_ROLLBACK_DATA_REJECTED");
            } catch (RuntimeException | Error rollback) {
                recovered = false;
                suppress(problem, rollback);
            }
            if (!recovered) FAILED_SAVES.put(manager, problem);
        }

        private void clear() {
            replacement = null;
            publish = null;
            nodes.clear();
            chunks.clear();
            complete = true;
        }
    }

    private static void suppress(Throwable problem, Throwable rollback) {
        if (problem != rollback) problem.addSuppressed(rollback);
    }

    private static boolean sameNbt(Map<Entity, CompoundTag> expected, Map<Entity, CompoundTag> current) {
        if (expected.size() != current.size()) return false;
        for (var entry : expected.entrySet()) {
            if (!entry.getValue().equals(current.get(entry.getKey()))) return false;
        }
        return true;
    }

    private static boolean sameEntities(List<Entity> actual, List<Entity> expected) {
        if (actual.size() != expected.size()) return false;
        for (int index = 0; index < actual.size(); index++) {
            if (actual.get(index) != expected.get(index)) return false;
        }
        return true;
    }

    private static CompoundTag tree(Entity entity, Map<Entity, CompoundTag> nodes) {
        CompoundTag node = Objects.requireNonNull(nodes.get(entity), "serialized entity").copy();
        if (!entity.getPassengers().isEmpty()) {
            ListTag passengers = new ListTag();
            for (Entity passenger : entity.getPassengers()) passengers.add(tree(passenger, nodes));
            node.put("Passengers", passengers);
        }
        return node;
    }

    private static void flatten(ChunkAccess chunk, CompoundTag tag, UUID vehicle,
            Map<UUID, Desired> desired, int depth) {
        if (depth > 128 || !tag.hasUUID("UUID")) throw new IllegalStateException("GENERATION_ENTITY_LIVE_INVALID_UUID_TREE");
        Tag raw = tag.get("Passengers");
        if (raw != null && (!(raw instanceof ListTag passengers)
                || (!passengers.isEmpty() && passengers.getElementType() != Tag.TAG_COMPOUND))) {
            throw new IllegalStateException("GENERATION_ENTITY_LIVE_INVALID_PASSENGERS");
        }
        ListTag passengers = tag.getList("Passengers", Tag.TAG_COMPOUND);
        List<UUID> children = new ArrayList<>(passengers.size());
        for (int index = 0; index < passengers.size(); index++) {
            CompoundTag child = passengers.getCompound(index);
            if (!child.hasUUID("UUID")) throw new IllegalStateException("GENERATION_ENTITY_LIVE_INVALID_PASSENGER_UUID");
            children.add(child.getUUID("UUID"));
        }
        CompoundTag node = tag.copy();
        node.remove("Passengers");
        UUID uuid = tag.getUUID("UUID");
        if (desired.putIfAbsent(uuid, new Desired(chunk, node, vehicle, List.copyOf(children))) != null) {
            throw new IllegalStateException("GENERATION_ENTITY_LIVE_DUPLICATE_UUID " + uuid);
        }
        for (int index = 0; index < passengers.size(); index++) {
            flatten(chunk, passengers.getCompound(index), uuid, desired, depth + 1);
        }
    }

    private static CompoundTag mergeConcurrent(CompoundTag baseline, CompoundTag requested,
            CompoundTag current, String path) {
        CompoundTag result = current.copy();
        Set<String> keys = new LinkedHashSet<>(baseline.getAllKeys());
        keys.addAll(requested.getAllKeys());
        for (String key : keys) {
            Tag before = baseline.get(key);
            Tag desired = requested.get(key);
            if (Objects.equals(before, desired)) continue;
            Tag live = current.get(key);
            if (Objects.equals(before, live) || Objects.equals(desired, live)) {
                if (desired == null) result.remove(key); else result.put(key, desired.copy());
            } else if (before instanceof CompoundTag original && desired instanceof CompoundTag update
                    && live instanceof CompoundTag latest) {
                result.put(key, mergeConcurrent(original, update, latest, path + "/" + key));
            } else {
                throw new IllegalStateException("GENERATION_ENTITY_LIVE_DATA_CONFLICT " + path + "/" + key);
            }
        }
        return result;
    }

    private static void loadNode(Entity entity, CompoundTag tag) {
        UUID uuid = entity.getUUID();
        int id = entity.getId();
        EntityInLevelCallback callback = ((NativeLimitedRegionEntityAccess) entity).meldrite$generationLevelCallback();
        CompoundTag node = tag.copy();
        node.remove("Passengers");
        if (!node.contains("CustomName")) entity.setCustomName(null);
        entity.load(node);
        if (!uuid.equals(entity.getUUID()) || entity.getId() != id || entity.isRemoved()
                || callback != ((NativeLimitedRegionEntityAccess) entity).meldrite$generationLevelCallback()) {
            throw new IllegalStateException("GENERATION_ENTITY_LIVE_LOAD_CHANGED_IDENTITY " + uuid);
        }
    }
}
