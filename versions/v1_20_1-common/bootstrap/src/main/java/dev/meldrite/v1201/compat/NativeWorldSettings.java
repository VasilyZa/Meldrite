package dev.meldrite.v1201.compat;

import java.util.Arrays;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import dev.meldrite.paper.configuration.ServerConfiguration;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import org.bukkit.craftbukkit.util.CraftSpawnCategory;
import org.bukkit.entity.SpawnCategory;

/** Runtime state for Bukkit's per-world settings that 1.20.1 does not persist natively. */
public final class NativeWorldSettings {
    private static volatile SpawnRules defaults = SpawnRules.DEFAULT;

    private NativeWorldSettings() { }

    private static State state(ServerLevel world) {
        return ((Access) Objects.requireNonNull(world, "world")).meldrite$worldSettings();
    }

    /** A world-owned immutable snapshot avoids map lookup and synchronization in native spawning. */
    public static SpawnRules spawnRules(ServerLevel world) {
        SpawnRules rules = state(world).spawnRules;
        return rules == null ? defaults : rules;
    }

    public static synchronized void reloadDefaults(MinecraftServer server) {
        if (!server.isSameThread()) throw new IllegalStateException("SPAWN_SETTINGS_RELOAD_OFF_PRIMARY");
        var configuration = ServerConfiguration.current().bukkit();
        int count = MobCategory.values().length;
        int[] limits = new int[count];
        long[] ticks = new long[count];
        Arrays.fill(limits, -1);
        Arrays.fill(ticks, -1L);
        for (MobCategory nativeCategory : MobCategory.values()) {
            SpawnCategory category = CraftSpawnCategory.toBukkit(nativeCategory);
            if (!CraftSpawnCategory.isValidForLimits(category)) continue;
            limits[nativeCategory.ordinal()] = configuration.getInt(CraftSpawnCategory.getConfigNameSpawnLimit(category), -1);
            ticks[nativeCategory.ordinal()] = configuration.getInt(CraftSpawnCategory.getConfigNameTicksPerSpawn(category), -1);
        }
        defaults = new SpawnRules(limits, ticks);
        for (ServerLevel world : server.getAllLevels()) {
            State settings = state(world);
            if (settings.spawnRules != null) settings.updateSpawnRules();
        }
    }

    public static int getDefaultSpawnLimit(SpawnCategory category) {
        valid(category);
        MobCategory nativeCategory = CraftSpawnCategory.toNMS(category);
        return defaults.limit(nativeCategory, nativeCategory.getMaxInstancesPerChunk());
    }

    public static long getDefaultTicksPerSpawns(SpawnCategory category) {
        valid(category);
        long ticks = defaults.ticks(CraftSpawnCategory.toNMS(category));
        return ticks < 0 ? CraftSpawnCategory.getDefaultTicksPerSpawn(category) : ticks;
    }

    public static synchronized int getSpawnLimit(ServerLevel world, SpawnCategory category) {
        valid(category);
        int limit = state(world).limits.getOrDefault(category, -1);
        return limit < 0 ? getDefaultSpawnLimit(category) : limit;
    }

    public static synchronized void setSpawnLimit(ServerLevel world, SpawnCategory category, int limit) {
        valid(category);
        State settings = state(world);
        if (limit < 0) settings.limits.remove(category);
        else settings.limits.put(category, limit);
        settings.updateSpawnRules();
    }

    public static synchronized long getTicksPerSpawns(ServerLevel world, SpawnCategory category) {
        valid(category);
        return state(world).ticks.getOrDefault(category, getDefaultTicksPerSpawns(category));
    }

    public static synchronized void setTicksPerSpawns(ServerLevel world, SpawnCategory category, int ticks) {
        valid(category);
        State settings = state(world);
        if (ticks < 0) settings.ticks.remove(category);
        else settings.ticks.put(category, (long) ticks);
        settings.updateSpawnRules();
    }

    public static synchronized boolean getKeepSpawnInMemory(ServerLevel world) {
        return state(world).keepSpawnInMemory;
    }

    public static synchronized void setKeepSpawnInMemory(ServerLevel world, boolean keep) {
        primary(world);
        State settings = state(world);
        if (!settings.preparingSpawn) reconcileSpawnTickets(world, settings, keep);
        settings.keepSpawnInMemory = keep;
    }

    /** Defers residency changes while vanilla waits for its initial 441 ticking chunks. */
    public static synchronized SpawnPreparation prepareSpawnRegion(ServerLevel world) {
        primary(world);
        State settings = state(world);
        if (settings.preparingSpawn) throw new IllegalStateException("SPAWN_REGION_PREPARATION_REENTRY");
        settings.spawnTicketPositions.add(new ChunkPos(world.getSharedSpawnPos()).toLong());
        settings.preparingSpawn = true;
        return new SpawnPreparation(world);
    }

    /** Called for the START operations in the native spawn-position setter. */
    public static synchronized void updateSpawnTicket(ServerLevel world, ChunkPos position, boolean add) {
        primary(world);
        State settings = state(world);
        // Preserve the preparation anchor even when a native command changes the spawn mid-wait.
        if (!settings.preparingSpawn) setSpawnTicket(world, settings, position, add && settings.keepSpawnInMemory);
    }

    private static void reconcileSpawnTickets(ServerLevel world, State settings, boolean keep) {
        ChunkPos current = new ChunkPos(world.getSharedSpawnPos());
        if (keep) setSpawnTicket(world, settings, current, true);
        settings.spawnTicketPositions.add(current.toLong());
        for (long key : List.copyOf(settings.spawnTicketPositions)) {
            if (!keep || key != current.toLong()) setSpawnTicket(world, settings, new ChunkPos(key), false);
        }
    }

    private static void setSpawnTicket(ServerLevel world, State settings, ChunkPos position, boolean keep) {
        try { NativeChunkTickets.setSpawnTicket(world, position, keep); }
        finally {
            if (NativeChunkTickets.hasSpawnTicket(world, position)) settings.spawnTicketPositions.add(position.toLong());
            else settings.spawnTicketPositions.remove(position.toLong());
        }
    }

    private static void primary(ServerLevel world) {
        if (!Objects.requireNonNull(world, "world").getServer().isSameThread()) throw new IllegalStateException("ASYNC_WORLD_WRITE");
    }

    public static final class SpawnPreparation implements AutoCloseable {
        private ServerLevel world;

        private SpawnPreparation(ServerLevel world) { this.world = world; }

        @Override public void close() {
            synchronized (NativeWorldSettings.class) {
                if (world == null) return;
                ServerLevel current = world;
                primary(current);
                world = null;
                State settings = state(current);
                settings.preparingSpawn = false;
                reconcileSpawnTickets(current, settings, settings.keepSpawnInMemory);
            }
        }
    }

    private static void valid(SpawnCategory category) {
        if (!CraftSpawnCategory.isValidForLimits(category)) {
            throw new IllegalArgumentException("SpawnCategory is not valid for world spawn settings: " + category);
        }
    }

    public interface Access {
        State meldrite$worldSettings();
    }

    public static final class State {
        // Worlds may be constructed before dynamic API enum publication.
        private final Map<SpawnCategory, Integer> limits = new IdentityHashMap<>();
        private final Map<SpawnCategory, Long> ticks = new IdentityHashMap<>();
        private volatile SpawnRules spawnRules;
        private boolean keepSpawnInMemory = true;
        private boolean preparingSpawn;
        private final Set<Long> spawnTicketPositions = new HashSet<>();

        private void updateSpawnRules() {
            SpawnRules base = defaults;
            int[] nativeLimits = base.limits.clone();
            long[] nativeTicks = base.ticks.clone();
            limits.forEach((category, limit) -> nativeLimits[CraftSpawnCategory.toNMS(category).ordinal()] = limit);
            ticks.forEach((category, interval) -> nativeTicks[CraftSpawnCategory.toNMS(category).ordinal()] = interval);
            spawnRules = new SpawnRules(nativeLimits, nativeTicks);
        }
    }

    public static final class SpawnRules {
        public static final SpawnRules DEFAULT = new SpawnRules(new int[0], new long[0]);
        private final int[] limits;
        private final long[] ticks;

        private SpawnRules(int[] limits, long[] ticks) {
            this.limits = limits;
            this.ticks = ticks;
        }

        public int limit(MobCategory category, int nativeLimit) {
            int ordinal = category.ordinal();
            return ordinal < limits.length && limits[ordinal] >= 0 ? limits[ordinal] : nativeLimit;
        }

        /** A negative interval delegates to the native persistent-category timing. */
        public long ticks(MobCategory category) {
            int ordinal = category.ordinal();
            return ordinal < ticks.length ? ticks[ordinal] : -1L;
        }
    }
}
