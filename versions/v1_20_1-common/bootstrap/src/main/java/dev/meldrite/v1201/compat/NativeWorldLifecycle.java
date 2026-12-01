package dev.meldrite.v1201.compat;

import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import dev.meldrite.paper.bootstrap.ProfileBootstrap;
import dev.meldrite.v1201.bridge.NativeWorldPort;
import dev.meldrite.v1201.hook.MinecraftServerPaperAccessMixin;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.ForcedChunksSavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.craftbukkit.v1_20_R1.CraftServer;
import org.bukkit.craftbukkit.v1_20_R1.CraftWorld;

/** Shared primary-thread world lifecycle. Loader callbacks retain their native event semantics. */
public final class NativeWorldLifecycle {
    private static final ThreadLocal<Boolean> DISCARDING = new ThreadLocal<>();
    private final CraftServer craftServer;
    private final MinecraftServer server;
    private final ProfileBootstrap profile;
    private final NativeWorldPort worlds;
    private final Set<ResourceKey<Level>> changing = new HashSet<>();

    public NativeWorldLifecycle(CraftServer server, ProfileBootstrap profile, NativeWorldPort worlds) {
        this.craftServer = server;
        this.server = server.getServer();
        this.profile = profile;
        this.worlds = worlds;
    }

    public static boolean discarding() { return Boolean.TRUE.equals(DISCARDING.get()); }
    public static NativeWorldData data(ServerLevel world) { return ((WorldLifecycleAccess) world).meldrite$worldData(); }

    public CraftWorld create(WorldCreator creator) {
        java.util.Objects.requireNonNull(creator, "creator");
        primary();
        if (server.overworld() == null) throw new IllegalStateException("WORLD_CREATION_BEFORE_NATIVE_WORLDS");
        var id = creator.key();
        var key = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(id.getNamespace(), id.getKey()));
        if (changing.contains(key)) throw new IllegalStateException("WORLD_LIFECYCLE_REENTRY: " + id);
        World named = craftServer.getWorld(creator.name());
        if (named != null) return (CraftWorld) named;
        if (server.getLevel(key) != null) throw new IllegalArgumentException("WORLD_KEY_ALREADY_LOADED: " + id);
        Path container = craftServer.getWorldContainer().toPath().toAbsolutePath().normalize();
        Path folder = container.resolve(creator.name()).normalize();
        if (!folder.startsWith(container) || folder.equals(container)) throw new IllegalArgumentException("WORLD_FOLDER_OUTSIDE_CONTAINER");
        if (Files.exists(folder) && !Files.isDirectory(folder)) throw new IllegalArgumentException("WORLD_FOLDER_IS_FILE: " + folder);
        changing.add(key);
        LevelStorageSource.LevelStorageAccess storage = null;
        ServerLevel level = null;
        boolean published = false;
        boolean bound = false;
        boolean loaderPublished = false;
        try {
            storage = LevelStorageSource.createDefault(container).validateAndCreateAccess(creator.name());
            folder = storage.getLevelPath(LevelResource.ROOT);
            ((WorldStorageAccess) storage).meldrite$worldRoot(folder);
            NativeWorldData.Loaded loaded = NativeWorldData.read(server, folder);
            CompoundTag original = loaded == null ? new CompoundTag() : loaded.original();
            CompoundTag metadata = original.getCompound("Data").getCompound("MeldriteWorld");
            if (metadata.contains("Dimension", 8) && !metadata.getString("Dimension").equals(key.location().toString())) {
                throw new IllegalArgumentException("WORLD_KEY_DIFFERS_FROM_SAVED_DATA: " + key.location());
            }
            World.Environment environment = metadata.contains("Environment", 8)
                    ? World.Environment.valueOf(metadata.getString("Environment")) : creator.environment();
            WorldType type = metadata.contains("WorldType", 8) ? WorldType.valueOf(metadata.getString("WorldType")) : creator.type();
            Registry<LevelStem> dimensions = loaded == null ? dimensions(creator, environment) : loaded.dimensions();
            LevelStem stem = dimensions.get(LevelStem.OVERWORLD);
            if (stem == null) throw new IllegalStateException("WORLD_GENERATOR_MISSING");
            PrimaryLevelData properties = loaded == null ? new PrimaryLevelData(
                    new LevelSettings(creator.name(), server.getDefaultGameType(), creator.hardcore(),
                            server.getWorldData().getDifficulty(), false, new GameRules(), server.getWorldData().getDataConfiguration()),
                    new WorldOptions(creator.seed(), creator.generateStructures(), false),
                    type == WorldType.FLAT ? PrimaryLevelData.SpecialWorldProperty.FLAT : PrimaryLevelData.SpecialWorldProperty.NONE,
                    Lifecycle.stable()) : loaded.data();
            var uid = NativeWorldData.uid(folder);
            if (craftServer.getWorld(uid) != null) throw new IllegalArgumentException("WORLD_UID_ALREADY_LOADED: " + uid);
            properties.setModdedInfo(server.getServerModName(), server.getModdedStatus().shouldReportAsModified());
            var generation = NativeWorldGeneration.prepare(server, creator, environment, uid, properties.worldGenOptions().seed(), stem);
            var owned = new NativeWorldData(storage, properties, NativeWorldData.registries(server, dimensions), original,
                    environment, type, generation.generator(), generation.biomeProvider());
            var access = (MinecraftServerPaperAccessMixin) server;
            List<net.minecraft.world.level.CustomSpawner> spawners = environment == World.Environment.NORMAL
                    ? List.of(new net.minecraft.world.level.levelgen.PhantomSpawner(), new net.minecraft.world.level.levelgen.PatrolSpawner(),
                            new net.minecraft.world.entity.npc.CatSpawner(), new net.minecraft.world.entity.ai.village.VillageSiege(),
                            new net.minecraft.world.entity.npc.WanderingTraderSpawner(properties)) : List.of();
            level = new ServerLevel(server, access.meldrite$worldExecutor(), storage, properties, key,
                    generation.stem(), new LoggerChunkProgressListener(0), properties.isDebugWorld(),
                    BiomeManager.obfuscateSeed(properties.worldGenOptions().seed()), spawners, true, null);
            ((WorldLifecycleAccess) level).meldrite$worldData(owned);
            access.meldrite$levels().put(key, level);
            published = true;
            worlds.bindIdentity(level, uid, creator.name(), environment.name());
            CraftWorld world = (CraftWorld) profile.bindWorld(NativeWorldPort.key(level), uid, creator.name());
            bound = true;
            generation.bind(world);
            if (generation.generator() != null) world.getPopulators().addAll(generation.generator().getDefaultPopulators(world));
            level.getWorldBorder().applySettings(properties.getWorldBorder());
            loaderPublished = true;
            try (var preparation = NativeWorldSettings.prepareSpawnRegion(level)) {
                NativeWorldSettings.setKeepSpawnInMemory(level, creator.keepSpawnLoaded() != net.kyori.adventure.util.TriState.FALSE);
                NativeWorldPlatform.loaded(level);
                craftServer.getPluginManager().callEvent(new org.bukkit.event.world.WorldInitEvent(world));
                if (!properties.isInitialized()) {
                    var fixed = generation.generator() == null ? null
                            : generation.generator().getFixedSpawnLocation(world, new java.util.Random(world.getSeed()));
                    if (fixed == null) MinecraftServer.setInitialSpawn(level, properties, false, properties.isDebugWorld());
                    else {
                        fixed.checkFinite();
                        if (fixed.getWorld() != world) throw new IllegalArgumentException("GENERATOR_SPAWN_IN_DIFFERENT_WORLD");
                        level.setDefaultSpawnPos(new net.minecraft.core.BlockPos(fixed.getBlockX(), fixed.getBlockY(), fixed.getBlockZ()), fixed.getYaw());
                    }
                    properties.setInitialized(true);
                }
                ForcedChunksSavedData forced = level.getDataStorage().get(ForcedChunksSavedData::load, "chunks");
                if (forced != null) {
                    for (long chunk : forced.getChunks()) level.getChunkSource().updateChunkForced(new net.minecraft.world.level.ChunkPos(chunk), true);
                    NativeWorldPlatform.restoreTickets(level, forced);
                }
            }
            craftServer.getPluginManager().callEvent(new org.bukkit.event.world.WorldLoadEvent(world));
            owned.save(level);
            return world;
        } catch (Throwable failure) {
            if (level != null) {
                if (published) ((MinecraftServerPaperAccessMixin) server).meldrite$levels().remove(key, level);
                if (loaderPublished) {
                    try { NativeWorldPlatform.unloaded(level); }
                    catch (Throwable cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
                }
                if (bound) {
                    try { profile.unbindWorld(NativeWorldPort.key(level)); }
                    catch (Throwable cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
                }
                worlds.unbindIdentity(level);
                try { close(level, false); }
                catch (Throwable cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            } else if (storage != null) {
                try { storage.close(); }
                catch (Throwable cleanup) { if (cleanup != failure) failure.addSuppressed(cleanup); }
            }
            if (failure instanceof RuntimeException runtime) throw runtime;
            if (failure instanceof Error error) throw error;
            throw new IllegalStateException("WORLD_CREATION_FAILED: " + creator.name(), failure);
        } finally { changing.remove(key); }
    }

    private Registry<LevelStem> dimensions(WorldCreator creator, World.Environment environment) {
        var access = server.registryAccess();
        var presetKey = switch (creator.type()) {
            case NORMAL -> WorldPresets.NORMAL;
            case FLAT -> WorldPresets.FLAT;
            case LARGE_BIOMES -> WorldPresets.LARGE_BIOMES;
            case AMPLIFIED -> WorldPresets.AMPLIFIED;
            default -> throw new UnsupportedOperationException("NATIVE_WORLD_TYPE_UNSUPPORTED: " + creator.type());
        };
        Registry<LevelStem> dimensions = access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(presetKey).value().createWorldDimensions().dimensions();
        LevelStem stem = switch (environment) {
            case NORMAL -> dimensions.get(LevelStem.OVERWORLD);
            case NETHER -> dimensions.get(LevelStem.NETHER);
            case THE_END -> dimensions.get(LevelStem.END);
            case CUSTOM -> access.registryOrThrow(Registries.LEVEL_STEM).get(new ResourceLocation(creator.key().getNamespace(), creator.key().getKey()));
        };
        if (stem == null) throw new IllegalArgumentException("WORLD_ENVIRONMENT_STEM_MISSING: " + environment);
        if (!creator.generatorSettings().isBlank()) {
            if (creator.type() != WorldType.FLAT) throw new UnsupportedOperationException("WORLD_GENERATOR_SETTINGS_REQUIRE_FLAT");
            var settings = FlatLevelGeneratorSettings.CODEC.parse(RegistryOps.create(JsonOps.INSTANCE, access),
                    com.google.gson.JsonParser.parseString(creator.generatorSettings())).getOrThrow(false,
                    message -> { throw new IllegalArgumentException("INVALID_WORLD_GENERATOR_SETTINGS: " + message); });
            stem = new LevelStem(stem.type(), new FlatLevelSource(settings));
        }
        return WorldDimensions.withOverworld(dimensions, stem.type(), stem.generator());
    }

    public boolean unload(World world, boolean save) {
        primary();
        if (world == null) return false;
        if (!(world instanceof CraftWorld craft)) return false;
        if (craftServer.getWorld(world.getUID()) != world) return false;
        ServerLevel level = craft.getHandle();
        WorldLifecycleAccess lifecycle = (WorldLifecycleAccess) level;
        if (level == server.overworld() || !level.players().isEmpty()
                || lifecycle.meldrite$worldTicking() || lifecycle.meldrite$worldSaving()
                || lifecycle.meldrite$worldUnloading()
                || NativeEntityTeleport.worldTransferInProgress(level)) return false;
        ResourceKey<Level> key = level.dimension();
        if (!changing.add(key)) throw new IllegalStateException("WORLD_LIFECYCLE_REENTRY: " + key.location());
        lifecycle.meldrite$worldUnloading(true);
        try {
            var event = new org.bukkit.event.world.WorldUnloadEvent(world);
            craftServer.getPluginManager().callEvent(event);
            if (event.isCancelled() || !level.players().isEmpty()) return false;
            if (save) level.save(null, true, false);
            if (!level.players().isEmpty()) return false;
            ((MinecraftServerPaperAccessMixin) server).meldrite$levels().remove(key, level);
            Throwable failure = null;
            try { NativeWorldPlatform.unloaded(level); }
            catch (Throwable unloaded) { failure = unloaded; }
            try { profile.unbindWorld(NativeWorldPort.key(level)); }
            catch (Throwable unbound) { if (failure == null) failure = unbound; else if (failure != unbound) failure.addSuppressed(unbound); }
            worlds.unbindIdentity(level);
            try { close(level, save); }
            catch (Throwable closed) { if (failure == null) failure = closed; else if (failure != closed) failure.addSuppressed(closed); }
            if (failure instanceof RuntimeException runtime) throw runtime;
            if (failure instanceof Error error) throw error;
            if (failure != null) throw new IllegalStateException("WORLD_UNLOAD_FAILED: " + world.getName(), failure);
            return true;
        } finally {
            lifecycle.meldrite$worldUnloading(false);
            changing.remove(key);
        }
    }

    private static void close(ServerLevel level, boolean save) throws IOException {
        Boolean previous = DISCARDING.get();
        if (!save) DISCARDING.set(true);
        try { level.close(); }
        finally {
            if (previous == null) DISCARDING.remove();
            else DISCARDING.set(previous);
        }
    }

    private void primary() {
        if (!server.isSameThread()) throw new IllegalStateException("ASYNC_WORLD_LIFECYCLE");
        if (craftServer.isStopping() || server.isStopped()) throw new IllegalStateException("WORLD_LIFECYCLE_DURING_SHUTDOWN");
    }
}
