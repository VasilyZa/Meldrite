package dev.meldrite.v1201.compat;

import dev.meldrite.paper.MeldriteConfiguredClassLoader;
import dev.meldrite.plugin.spi.PluginScope;
import dev.meldrite.v1201.hook.ChunkTicketStateAccessMixin;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.BiFunction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.Ticket;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.SortedArraySet;
import net.minecraft.util.Unit;
import net.minecraft.world.level.ChunkPos;
import org.bukkit.Chunk;
import org.bukkit.plugin.Plugin;

/** Tracks Bukkit-owned tickets while the native ticket manager controls chunk residency. */
public final class NativeChunkTickets {
    // Region tickets use distance, so 33 - 2 gives the entity-ticking ticket level 31.
    private static final int ENTITY_TICKING_DISTANCE = 2;
    private static final int SPAWN_DISTANCE = 11;
    private static final TicketType<ChunkPos> BUKKIT_LOAD = TicketType.create("meldrite_bukkit_load", Comparator.comparingLong(ChunkPos::toLong));
    private static final Map<Plugin, Owner> OWNERS = new IdentityHashMap<>();
    private static final Map<ServerLevel, Set<Long>> LOAD_TICKETS = new WeakHashMap<>();

    private NativeChunkTickets() { }

    public static synchronized boolean addPlugin(ServerLevel world, int x, int z, Plugin plugin) {
        writable(world);
        Objects.requireNonNull(plugin, "plugin");
        if (!plugin.isEnabled()) throw new IllegalStateException("PLUGIN_NOT_ENABLED: " + plugin.getName());
        Owner owner = owner(world, plugin);
        ChunkPos position = new ChunkPos(x, z);
        boolean present = owner.contains(world, position.toLong());
        owner.update(world, position, true);
        try {
            // Bukkit's add-ticket entry point also synchronously loads the requested chunk.
            world.getChunk(x, z);
            if (owner.closed || owner.scope.isClosed() || !plugin.isEnabled()) {
                throw new IllegalStateException("PLUGIN_SCOPE_CLOSED: " + plugin.getName());
            }
        } catch (RuntimeException | Error failure) {
            if (!present || owner.closed || owner.scope.isClosed() || !plugin.isEnabled()) {
                try { owner.release(world, position); }
                catch (RuntimeException | Error cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            }
            throw failure;
        }
        return !present;
    }

    public static synchronized boolean removePlugin(ServerLevel world, int x, int z, Plugin plugin) {
        writable(world);
        Objects.requireNonNull(plugin, "plugin");
        Owner owner = OWNERS.get(plugin);
        long key = ChunkPos.asLong(x, z);
        if (owner == null || !owner.contains(world, key)) return false;
        owner.update(world, new ChunkPos(key), false);
        owner.forgetIfReleased();
        return true;
    }

    public static synchronized void removePlugins(ServerLevel world, Plugin plugin) {
        writable(world);
        Objects.requireNonNull(plugin, "plugin");
        Owner owner = OWNERS.get(plugin);
        if (owner != null) owner.releaseWorld(world);
    }

    public static synchronized Set<Plugin> plugins(ServerLevel world, int x, int z) {
        long key = ChunkPos.asLong(x, z);
        Set<Plugin> result = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Owner owner : OWNERS.values()) if (owner.contains(world, key)) result.add(owner.plugin);
        return Collections.unmodifiableSet(result);
    }

    public static synchronized Map<Plugin, Collection<Chunk>> allPlugins(ServerLevel world,
            BiFunction<Integer, Integer, Chunk> chunkFactory) {
        Map<Plugin, Collection<Chunk>> result = new IdentityHashMap<>();
        for (Owner owner : List.copyOf(OWNERS.values())) {
            Set<Long> chunks = owner.chunks.get(world);
            if (chunks == null) continue;
            List<Chunk> values = new ArrayList<>();
            for (long key : List.copyOf(chunks)) values.add(chunkFactory.apply(ChunkPos.getX(key), ChunkPos.getZ(key)));
            result.put(owner.plugin, List.copyOf(values));
        }
        return Collections.unmodifiableMap(result);
    }

    public static synchronized boolean addLoad(ServerLevel world, int x, int z) {
        writable(world);
        ChunkPos position = new ChunkPos(x, z);
        boolean present = LOAD_TICKETS.getOrDefault(world, Set.of()).contains(position.toLong());
        try { updateTicket(world, position, BUKKIT_LOAD, ENTITY_TICKING_DISTANCE, position, true); }
        finally { record(LOAD_TICKETS, world, position, BUKKIT_LOAD, ENTITY_TICKING_DISTANCE); }
        return !present;
    }

    public static synchronized boolean removeLoad(ServerLevel world, int x, int z) {
        writable(world);
        ChunkPos position = new ChunkPos(x, z);
        if (!LOAD_TICKETS.getOrDefault(world, Set.of()).contains(position.toLong())) return false;
        try { updateTicket(world, position, BUKKIT_LOAD, ENTITY_TICKING_DISTANCE, position, false); }
        finally { record(LOAD_TICKETS, world, position, BUKKIT_LOAD, ENTITY_TICKING_DISTANCE); }
        return true;
    }

    static void setSpawnTicket(ServerLevel world, ChunkPos position, boolean keep) {
        primary(world);
        updateTicket(world, position, TicketType.START, SPAWN_DISTANCE, Unit.INSTANCE, keep);
    }

    static boolean hasSpawnTicket(ServerLevel world, ChunkPos position) {
        return hasTicket(world, position, TicketType.START, SPAWN_DISTANCE);
    }

    /** Releases only the ticket types owned here. Native/Forge forced tickets have separate owners. */
    public static synchronized void releaseWorld(ServerLevel world) {
        primary(world);
        IllegalStateException failure = null;
        for (Owner owner : List.copyOf(OWNERS.values())) {
            try { owner.releaseWorld(world); }
            catch (RuntimeException | Error cleanup) { failure = cleanupFailure(failure, cleanup); }
        }
        for (long key : List.copyOf(LOAD_TICKETS.getOrDefault(world, Set.of()))) {
            ChunkPos position = new ChunkPos(key);
            try {
                try { writeTicket(world, position, BUKKIT_LOAD, ENTITY_TICKING_DISTANCE, position, false); }
                finally { record(LOAD_TICKETS, world, position, BUKKIT_LOAD, ENTITY_TICKING_DISTANCE); }
                requireState(world, position, BUKKIT_LOAD, ENTITY_TICKING_DISTANCE, false);
            } catch (RuntimeException | Error cleanup) { failure = cleanupFailure(failure, cleanup); }
        }
        if (failure != null) throw failure;
    }

    /** Drops world references once native close reaches its terminal lifecycle boundary. */
    public static synchronized void forgetWorld(ServerLevel world) {
        LOAD_TICKETS.remove(world);
        for (Owner owner : List.copyOf(OWNERS.values())) {
            owner.chunks.remove(world);
            owner.forgetIfReleased();
        }
    }

    private static Owner owner(ServerLevel world, Plugin plugin) {
        if (!(plugin.getClass().getClassLoader() instanceof MeldriteConfiguredClassLoader loader) || loader.getPlugin() != plugin) {
            throw new IllegalArgumentException("UNKNOWN_PLUGIN_OWNER: " + plugin.getName());
        }
        PluginScope scope = loader.activationScope();
        Owner owner = OWNERS.get(plugin);
        if (owner != null && (owner.closed || owner.scope != scope)) {
            owner.close();
            owner = null;
        }
        if (owner == null) {
            owner = new Owner(world.getServer(), plugin, scope);
            OWNERS.put(plugin, owner);
            scope.register(owner);
        }
        if (owner.server != world.getServer()) throw new IllegalArgumentException("PLUGIN_TICKET_FOREIGN_SERVER");
        return owner;
    }

    private static <T> void updateTicket(ServerLevel world, ChunkPos position, TicketType<T> type, int distance, T value, boolean add) {
        boolean before = hasTicket(world, position, type, distance);
        try {
            writeTicket(world, position, type, distance, value, add);
            requireState(world, position, type, distance, add);
        } catch (RuntimeException | Error failure) {
            try {
                // Restore registration through the native API so its scheduler also observes the rollback.
                writeTicket(world, position, type, distance, value, before);
                requireState(world, position, type, distance, before);
            } catch (RuntimeException | Error rollback) { if (rollback != failure) failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private static <T> void writeTicket(ServerLevel world, ChunkPos position, TicketType<T> type, int distance, T value, boolean add) {
        if (add) world.getChunkSource().addRegionTicket(type, position, distance, value);
        else world.getChunkSource().removeRegionTicket(type, position, distance, value);
    }

    private static void requireState(ServerLevel world, ChunkPos position, TicketType<?> type, int distance, boolean present) {
        boolean actual = hasTicket(world, position, type, distance);
        if (actual != present) {
            throw new IllegalStateException("CHUNK_TICKET_STATE_MISMATCH: " + type + " " + position + " " + actual);
        }
    }

    private static boolean hasTicket(ServerLevel world, ChunkPos position, TicketType<?> type, int distance) {
        var manager = (ChunkTicketStateAccessMixin) world.getChunkSource().chunkMap.getDistanceManager();
        int level = ChunkLevel.byStatus(FullChunkStatus.FULL) - distance;
        // This registry owns native tickets. A scheduler may derive ticking state in another structure.
        return contains(manager.meldrite$loadingTickets().get(position.toLong()), type, level);
    }

    private static boolean contains(SortedArraySet<Ticket<?>> tickets, TicketType<?> type, int level) {
        if (tickets == null) return false;
        for (Ticket<?> ticket : tickets) if (ticket.getType() == type && ticket.getTicketLevel() == level) return true;
        return false;
    }

    private static void record(Map<ServerLevel, Set<Long>> worlds, ServerLevel world, ChunkPos position, TicketType<?> type, int distance) {
        if (hasTicket(world, position, type, distance)) {
            worlds.computeIfAbsent(world, ignored -> new HashSet<>()).add(position.toLong());
        } else {
            Set<Long> chunks = worlds.get(world);
            if (chunks != null) {
                chunks.remove(position.toLong());
                if (chunks.isEmpty()) worlds.remove(world);
            }
        }
    }

    private static void writable(ServerLevel world) {
        primary(world);
        if (((WorldLifecycleAccess) world).meldrite$worldClosed()) throw new IllegalStateException("WORLD_CHUNK_TICKETS_CLOSED");
    }

    private static void primary(ServerLevel world) {
        if (!Objects.requireNonNull(world, "world").getServer().isSameThread()) throw new IllegalStateException("ASYNC_WORLD_WRITE");
    }

    private static IllegalStateException cleanupFailure(IllegalStateException aggregate, Throwable failure) {
        if (aggregate == null) aggregate = new IllegalStateException("CHUNK_TICKET_RELEASE_FAILED");
        aggregate.addSuppressed(failure);
        return aggregate;
    }

    private static final class Owner implements AutoCloseable {
        private final MinecraftServer server;
        private final Plugin plugin;
        private final PluginScope scope;
        // Each activation has a distinct type, so ownership never depends on plugin names or identity-hash collisions.
        private final TicketType<Unit> type;
        private final Map<ServerLevel, Set<Long>> chunks = new WeakHashMap<>();
        private boolean closed;

        private Owner(MinecraftServer server, Plugin plugin, PluginScope scope) {
            this.server = server;
            this.plugin = plugin;
            this.scope = scope;
            type = TicketType.<Unit>create("meldrite_plugin_" + plugin.getName(), Comparator.naturalOrder());
        }

        private boolean contains(ServerLevel world, long key) {
            return chunks.getOrDefault(world, Set.of()).contains(key);
        }

        private void update(ServerLevel world, ChunkPos position, boolean add) {
            try { updateTicket(world, position, type, ENTITY_TICKING_DISTANCE, Unit.INSTANCE, add); }
            finally { record(chunks, world, position, type, ENTITY_TICKING_DISTANCE); }
        }

        private void release(ServerLevel world, ChunkPos position) {
            try { writeTicket(world, position, type, ENTITY_TICKING_DISTANCE, Unit.INSTANCE, false); }
            finally { record(chunks, world, position, type, ENTITY_TICKING_DISTANCE); }
            requireState(world, position, type, ENTITY_TICKING_DISTANCE, false);
            forgetIfReleased();
        }

        private void releaseWorld(ServerLevel world) {
            IllegalStateException failure = null;
            for (long key : List.copyOf(chunks.getOrDefault(world, Set.of()))) {
                try { release(world, new ChunkPos(key)); }
                catch (RuntimeException | Error cleanup) { failure = cleanupFailure(failure, cleanup); }
            }
            forgetIfReleased();
            if (failure != null) throw failure;
        }

        private void forgetIfReleased() {
            if (closed && chunks.isEmpty()) OWNERS.remove(plugin, this);
        }

        @Override public void close() {
            synchronized (NativeChunkTickets.class) {
                if (!server.isSameThread()) throw new IllegalStateException("ASYNC_WORLD_WRITE");
                closed = true;
                IllegalStateException failure = null;
                for (ServerLevel world : List.copyOf(chunks.keySet())) {
                    try { releaseWorld(world); }
                    catch (RuntimeException | Error cleanup) { failure = cleanupFailure(failure, cleanup); }
                }
                forgetIfReleased();
                if (failure != null) throw failure;
            }
        }
    }
}
