package dev.meldrite.v1201.compat;

import com.mojang.serialization.Lifecycle;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.PrimaryLevelData;
import org.bukkit.World;
import org.bukkit.WorldType;

/** Owns native level.dat and the directory lock for one dynamically opened world. */
public final class NativeWorldData implements AutoCloseable {
    public record Loaded(PrimaryLevelData data, Registry<LevelStem> dimensions, CompoundTag original) { }

    private final LevelStorageSource.LevelStorageAccess storage;
    private final PrimaryLevelData data;
    private final RegistryAccess registries;
    private final World.Environment environment;
    private final WorldType type;
    private final org.bukkit.generator.ChunkGenerator generator;
    private final org.bukkit.generator.BiomeProvider biomeProvider;
    private CompoundTag original;
    private boolean closed;

    public NativeWorldData(LevelStorageSource.LevelStorageAccess storage, PrimaryLevelData data,
                           RegistryAccess registries, CompoundTag original, World.Environment environment,
                           WorldType type, org.bukkit.generator.ChunkGenerator generator,
                           org.bukkit.generator.BiomeProvider biomeProvider) {
        this.storage = storage;
        this.data = data;
        this.registries = registries;
        this.original = original;
        this.environment = environment;
        this.type = type;
        this.generator = generator;
        this.biomeProvider = biomeProvider;
    }

    public Path folder() { return storage.getLevelPath(LevelResource.ROOT); }
    public PrimaryLevelData data() { return data; }
    public WorldType type() { return type; }
    public org.bukkit.generator.ChunkGenerator generator() { return generator; }
    public org.bukkit.generator.BiomeProvider biomeProvider() { return biomeProvider; }
    public net.minecraft.world.level.chunk.ChunkGenerator nativeGenerator() {
        return registries.registryOrThrow(Registries.LEVEL_STEM).getOrThrow(LevelStem.OVERWORLD).generator();
    }

    public void save(ServerLevel world) {
        if (closed) throw new IllegalStateException("WORLD_STORAGE_CLOSED");
        if (!world.getServer().isSameThread()) throw new IllegalStateException("ASYNC_WORLD_SAVE");
        data.setWorldBorder(world.getWorldBorder().createSettings());
        CompoundTag encoded = data.createTag(registries, null);
        if (!encoded.contains("WorldGenSettings", 10)) throw new IllegalStateException("WORLD_GENERATOR_ENCODING_FAILED");
        CompoundTag root = original.copy();
        CompoundTag values = root.getCompound("Data");
        values.merge(encoded);
        CompoundTag metadata = new CompoundTag();
        metadata.putString("Dimension", world.dimension().location().toString());
        metadata.putString("Environment", environment.name());
        metadata.putString("WorldType", type.name());
        values.put("MeldriteWorld", metadata);
        root.put("Data", values);
        NativeWorldPlatform.writeAdditional(data, root);
        try {
            Path temporary = Files.createTempFile(folder(), "level", ".dat.tmp");
            try {
                NbtIo.writeCompressed(root, temporary.toFile());
                Path target = folder().resolve("level.dat");
                if (Files.exists(target)) {
                    Path backup = Files.createTempFile(folder(), "level-old", ".dat.tmp");
                    try {
                        Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
                        Files.move(backup, folder().resolve("level.dat_old"), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    } finally { Files.deleteIfExists(backup); }
                }
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                original = root;
            } finally { Files.deleteIfExists(temporary); }
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException("WORLD_METADATA_SAVE_FAILED: " + folder(), failure);
        }
    }

    public static Loaded read(MinecraftServer server, Path folder) throws IOException {
        Path current = folder.resolve("level.dat");
        Path backup = folder.resolve("level.dat_old");
        if (!Files.exists(current) && !Files.exists(backup)) {
            if (Files.exists(folder.resolve("region")) || Files.exists(folder.resolve("entities"))) {
                throw new IOException("WORLD_METADATA_MISSING: " + folder);
            }
            return null;
        }
        Loaded loaded;
        try { loaded = readFile(server, current); }
        catch (FutureWorldData failure) { throw failure; }
        catch (RuntimeException | IOException first) {
            try {
                loaded = readFile(server, backup);
            } catch (RuntimeException | IOException failure) {
                failure.addSuppressed(first);
                throw failure;
            }
            org.slf4j.LoggerFactory.getLogger("Meldrite").warn("WORLD_METADATA_BACKUP_USED {}", folder, first);
        }
        // Native Mod callbacks can change process state. Once metadata is selected, failures propagate
        // without replaying those callbacks against a different save.
        NativeWorldPlatform.readAdditional(loaded.original(), folder);
        return loaded;
    }

    private static Loaded readFile(MinecraftServer server, Path file) throws IOException {
        CompoundTag root = NbtIo.readCompressed(file.toFile());
        if (!root.contains("Data", 10)) throw new IOException("WORLD_METADATA_INVALID: " + file);
        int version = NbtUtils.getDataVersion(root.getCompound("Data"), -1);
        if (version > SharedConstants.getCurrentVersion().getDataVersion().getVersion()) {
            throw new FutureWorldData("WORLD_DATA_VERSION_NEWER: " + file + " version=" + version);
        }
        // Native bake gives datapack dimensions precedence. An independently saved world owns its stems.
        var overrides = new MappedRegistry<LevelStem>(Registries.LEVEL_STEM, Lifecycle.stable()).freeze();
        var parsed = LevelStorageSource.getLevelData(RegistryOps.create(NbtOps.INSTANCE, server.registryAccess()),
                server.getWorldData().getDataConfiguration(), overrides,
                Lifecycle.stable()).apply(file, server.getFixerUpper());
        if (!(parsed.getFirst() instanceof PrimaryLevelData data)) throw new IOException("WORLD_DATA_TYPE_INVALID");
        return new Loaded(data, parsed.getSecond().dimensions(), root);
    }

    public static RegistryAccess registries(MinecraftServer server, Registry<LevelStem> dimensions) {
        return new RegistryAccess.ImmutableRegistryAccess(java.util.stream.Stream.concat(
                server.registryAccess().registries().filter(entry -> !entry.key().equals(Registries.LEVEL_STEM)),
                java.util.stream.Stream.of(new RegistryAccess.RegistryEntry<>(Registries.LEVEL_STEM, dimensions))));
    }

    public static UUID uid(Path folder) throws IOException {
        Path file = folder.resolve("uid.dat");
        if (Files.exists(file)) {
            try (var input = new DataInputStream(Files.newInputStream(file))) {
                UUID uid = new UUID(input.readLong(), input.readLong());
                if (input.read() != -1) throw new IOException("WORLD_UID_INVALID: " + file);
                return uid;
            }
        }
        UUID uid = UUID.randomUUID();
        Path temporary = Files.createTempFile(folder, "uid", ".dat.tmp");
        try {
            try (var output = new DataOutputStream(Files.newOutputStream(temporary))) {
                output.writeLong(uid.getMostSignificantBits());
                output.writeLong(uid.getLeastSignificantBits());
            }
            Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(temporary); }
        return uid;
    }

    @Override public void close() throws IOException {
        if (!closed) {
            storage.close();
            closed = true;
        }
    }

    private static final class FutureWorldData extends IOException {
        private FutureWorldData(String message) { super(message); }
    }
}
