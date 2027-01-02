package dev.meldrite.v1201.compat;

import java.util.List;
import java.util.Random;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import org.bukkit.craftbukkit.v1_20_R1.generator.CraftLimitedRegion;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;
import org.bukkit.Chunk;
import org.bukkit.World;

/** Runs Bukkit population once after the chunk status completes native decoration. */
public final class NativeBlockPopulation {
    public static final int COMPLETE = 0;
    public static final int PENDING = 1;
    public static final int RUNNING = 2;
    public static final int FAILED = 3;

    private static final ClassValue<Boolean> REGION_POPULATOR = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("populate", WorldInfo.class, Random.class, int.class, int.class,
                        LimitedRegion.class).getDeclaringClass() != BlockPopulator.class;
            } catch (NoSuchMethodException failure) {
                throw new IllegalStateException("BLOCK_POPULATOR_API_MISMATCH", failure);
            }
        }
    };
    private static final ClassValue<Boolean> LEGACY_POPULATOR = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod("populate", World.class, Random.class, Chunk.class)
                        .getDeclaringClass() != BlockPopulator.class;
            } catch (NoSuchMethodException failure) {
                throw new IllegalStateException("BLOCK_POPULATOR_API_MISMATCH", failure);
            }
        }
    };

    private NativeBlockPopulation() { }

    public static boolean hasRegionPopulators(ServerLevel level) {
        var world = ((WorldBukkitAccess) level).meldrite$getBukkitWorld();
        if (world == null) return false;
        // CraftWorld's populator list is copy-on-write; iteration already has a stable snapshot.
        for (BlockPopulator populator : world.getPopulators()) {
            if (REGION_POPULATOR.get(populator.getClass())) return true;
        }
        return false;
    }

    public static void populate(WorldGenLevel access, ChunkAccess chunk) {
        var world = ((WorldBukkitAccess) access.getLevel()).meldrite$getBukkitWorld();
        if (world == null || world.getPopulators().isEmpty()) return;
        List<BlockPopulator> populators = List.copyOf(world.getPopulators());
        var position = chunk.getPos();
        long seed = new WorldgenRandom(new LegacyRandomSource(access.getSeed())).setDecorationSeed(
                access.getSeed(), position.getMinBlockX(), position.getMinBlockZ());
        try (CraftLimitedRegion region = new CraftLimitedRegion(access, position)) {
            for (BlockPopulator populator : populators) {
                if (REGION_POPULATOR.get(populator.getClass())) {
                    populator.populate(world, new Random(seed), position.x, position.z, region);
                }
            }
            region.commitEntities();
        }
        if (populators.stream().anyMatch(populator -> LEGACY_POPULATOR.get(populator.getClass()))) {
            ((NativeChunkPopulationAccess) chunk).meldrite$setLegacyPopulationState(PENDING);
        }
    }

    /** Called on the server thread after the FULL future has published the live chunk. */
    public static void populateLegacy(LevelChunk chunk) {
        ServerLevel level = (ServerLevel) chunk.getLevel();
        if (!level.getServer().isSameThread()) throw new IllegalStateException("LEGACY_POPULATION_WRONG_THREAD");
        var state = (NativeChunkPopulationAccess) chunk;
        int current = state.meldrite$getLegacyPopulationState();
        if (current == FAILED) {
            throw new IllegalStateException("LEGACY_BLOCK_POPULATION_PREVIOUSLY_FAILED "
                    + level.dimension().location() + " " + chunk.getPos());
        }
        if (current != PENDING) return;
        var world = ((WorldBukkitAccess) level).meldrite$getBukkitWorld();
        if (world == null) throw new IllegalStateException("LEGACY_POPULATION_WORLD_MISSING");
        List<BlockPopulator> populators = List.copyOf(world.getPopulators());
        Random random = new Random(world.getSeed());
        long xSeed = random.nextLong() / 2L * 2L + 1L;
        long zSeed = random.nextLong() / 2L * 2L + 1L;
        random.setSeed((chunk.getPos().x * xSeed + chunk.getPos().z * zSeed) ^ world.getSeed());
        state.meldrite$setLegacyPopulationState(RUNNING);
        try {
            Chunk facade = world.getChunkAt(chunk.getPos().x, chunk.getPos().z);
            for (BlockPopulator populator : populators) {
                if (LEGACY_POPULATOR.get(populator.getClass())) populator.populate(world, random, facade);
            }
            state.meldrite$setLegacyPopulationState(COMPLETE);
        } catch (RuntimeException | Error failure) {
            // A callback may have committed partial world changes. Preserve the failure
            // instead of replaying arbitrary plugin code on a later lookup or restart.
            state.meldrite$setLegacyPopulationState(FAILED);
            throw failure;
        }
    }
}
