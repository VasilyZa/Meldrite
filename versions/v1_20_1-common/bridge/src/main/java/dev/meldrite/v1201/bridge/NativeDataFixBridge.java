package dev.meldrite.v1201.bridge;

import com.mojang.datafixers.DSL;
import com.mojang.datafixers.DataFixUtils;
import com.mojang.datafixers.DataFixer;
import com.mojang.datafixers.types.Type;
import com.mojang.serialization.Dynamic;
import dev.meldrite.bridge.DataFixPort;
import dev.meldrite.foundation.ResourceKey;
import net.minecraft.SharedConstants;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Objects;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * Minecraft 1.20.1 DFU over a single named binary NBT value, raw or GZIP compressed.
 * Migration keys use the registry minecraft:datafix and the minecraft entry named
 * by a {@link References} type, for example minecraft:item_stack or minecraft:block_name.
 * The value is the reference's native data, including scalar roots for name types.
 * Container/envelope decoding belongs to the caller.
 *
 * <p>Versions use native data-version numbers. The source may be -1 for the native
 * unknown/legacy schema. Both ends must be between -1 and WORLD_VERSION (3465).
 * Equal versions retain the opaque, defensive-copy contract. Forward migrations
 * preserve the root name and compression, and update an existing integer root
 * DataVersion after checking it against the supplied source version.
 *
 * <p>Unknown fields travel through native schema remainders, including Mod NBT.
 * Root namespaced extensions and Forge/Bukkit persistent data are retained when
 * a native fix reconstructs the root without carrying its original remainder.
 * Unknown entity/block-entity choices can fail native schema validation. Strict
 * source/result reads reject partial schema data. The public DataFixer API itself
 * exposes neither the rewrite DataResult nor every internal fallback diagnostic.
 */
public final class NativeDataFixBridge implements DataFixPort {
    private static final int MAX_DATA_VERSION = SharedConstants.WORLD_VERSION;

    @Override public byte[] update(ResourceKey dataType, int fromVersion, int toVersion, byte[] input) {
        Objects.requireNonNull(dataType, "dataType");
        Objects.requireNonNull(input, "input");
        String context = dataType + " " + fromVersion + " -> " + toVersion;
        if (fromVersion < -1 || toVersion < -1) {
            throw new IllegalArgumentException("INVALID_NATIVE_DATA_FIX_VERSION: " + context);
        }
        if (fromVersion > MAX_DATA_VERSION || toVersion > MAX_DATA_VERSION) {
            throw new UnsupportedOperationException("UNSUPPORTED_NATIVE_DATA_FIX_VERSION: " + context
                    + "; maximum=" + MAX_DATA_VERSION);
        }
        if (fromVersion > toVersion) {
            throw new UnsupportedOperationException("UNSUPPORTED_NATIVE_DATA_FIX_DOWNGRADE: " + context);
        }
        if (fromVersion == toVersion) return input.clone();

        DSL.TypeReference reference = reference(dataType);
        EncodedNbt encoded;
        try {
            encoded = read(input);
        } catch (IOException | RuntimeException failure) {
            throw new IllegalArgumentException("INVALID_NATIVE_DATA_FIX_NBT: " + context, failure);
        }
        boolean versioned = encoded.value() instanceof CompoundTag compound && compound.contains("DataVersion");
        if (versioned) {
            var compound = (CompoundTag) encoded.value();
            if (!compound.contains("DataVersion", Tag.TAG_INT) || compound.getInt("DataVersion") != fromVersion) {
                throw new IllegalArgumentException("INVALID_NATIVE_DATA_FIX_DATA_VERSION: " + context
                        + "; embedded=" + compound.get("DataVersion"));
            }
        }

        DataFixer fixer = DataFixers.getDataFixer();
        Type<?> sourceType = nativeType(fixer, reference, fromVersion, context);
        Type<?> targetType = nativeType(fixer, reference, toVersion, context);
        validate(sourceType, encoded.value(), "INVALID_NATIVE_DATA_FIX_INPUT: " + context);
        Tag result;
        try {
            result = fixer.update(reference, new Dynamic<Tag>(NbtOps.INSTANCE, encoded.value()),
                    fromVersion, toVersion).getValue();
        } catch (RuntimeException failure) {
            throw new IllegalStateException("NATIVE_DATA_FIX_FAILED: " + context, failure);
        }
        preserveRootExtensions(encoded.value(), result);
        validate(targetType, result, "INVALID_NATIVE_DATA_FIX_RESULT: " + context);
        if (versioned) {
            if (!(result instanceof CompoundTag compound)) {
                throw new IllegalStateException("INVALID_NATIVE_DATA_FIX_RESULT: " + context
                        + "; versioned root changed type");
            }
            compound.putInt("DataVersion", toVersion);
        }
        try {
            return write(result, encoded.rootName(), encoded.compressed());
        } catch (IOException failure) {
            throw new IllegalStateException("NATIVE_DATA_FIX_ENCODING_FAILED: " + context, failure);
        }
    }

    private static void preserveRootExtensions(Tag input, Tag output) {
        if (!(input instanceof CompoundTag source) || !(output instanceof CompoundTag target)) return;
        for (String key : source.getAllKeys()) {
            if (!target.contains(key) && (key.indexOf(':') >= 0 || key.equals("ForgeCaps")
                    || key.equals("ForgeData") || key.equals("BukkitValues") || key.equals("PublicBukkitValues"))) {
                target.put(key, Objects.requireNonNull(source.get(key)).copy());
            }
        }
    }

    private static DSL.TypeReference reference(ResourceKey key) {
        if (!key.registryNamespace().equals("minecraft") || !key.registryPath().equals("datafix")
                || !key.entryNamespace().equals("minecraft")) {
            throw new UnsupportedOperationException("UNSUPPORTED_NATIVE_DATA_FIX_TYPE: " + key);
        }
        return switch (key.entryPath()) {
            case "level" -> References.LEVEL;
            case "player" -> References.PLAYER;
            case "chunk" -> References.CHUNK;
            case "hotbar" -> References.HOTBAR;
            case "options" -> References.OPTIONS;
            case "structure" -> References.STRUCTURE;
            case "stats" -> References.STATS;
            case "saved_data" -> References.SAVED_DATA;
            case "advancements" -> References.ADVANCEMENTS;
            case "poi_chunk" -> References.POI_CHUNK;
            case "entity_chunk" -> References.ENTITY_CHUNK;
            case "block_entity" -> References.BLOCK_ENTITY;
            case "item_stack" -> References.ITEM_STACK;
            case "block_state" -> References.BLOCK_STATE;
            case "entity_name" -> References.ENTITY_NAME;
            case "entity_tree" -> References.ENTITY_TREE;
            case "entity" -> References.ENTITY;
            case "block_name" -> References.BLOCK_NAME;
            case "item_name" -> References.ITEM_NAME;
            case "game_event_name" -> References.GAME_EVENT_NAME;
            case "untagged_spawner" -> References.UNTAGGED_SPAWNER;
            case "structure_feature" -> References.STRUCTURE_FEATURE;
            case "objective" -> References.OBJECTIVE;
            case "team" -> References.TEAM;
            case "recipe" -> References.RECIPE;
            case "biome" -> References.BIOME;
            case "multi_noise_biome_source_parameter_list" -> References.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST;
            case "world_gen_settings" -> References.WORLD_GEN_SETTINGS;
            default -> throw new UnsupportedOperationException("UNSUPPORTED_NATIVE_DATA_FIX_TYPE: " + key);
        };
    }

    private static Type<?> nativeType(DataFixer fixer, DSL.TypeReference reference, int version, String context) {
        try {
            return fixer.getSchema(DataFixUtils.makeKey(version)).getType(reference);
        } catch (IllegalArgumentException | IllegalStateException failure) {
            throw new UnsupportedOperationException("UNSUPPORTED_NATIVE_DATA_FIX_SCHEMA: " + context
                    + "; schemaVersion=" + version, failure);
        }
    }

    private static void validate(Type<?> type, Tag value, String diagnostic) {
        var error = type.read(new Dynamic<Tag>(NbtOps.INSTANCE, value)).error();
        if (error.isPresent()) throw new IllegalArgumentException(diagnostic + "; " + error.get().message());
    }

    private static EncodedNbt read(byte[] encoded) throws IOException {
        boolean compressed = encoded.length >= 2 && (encoded[0] & 255) == 31 && (encoded[1] & 255) == 139;
        var bytes = new ByteArrayInputStream(encoded);
        try (var input = new DataInputStream(compressed ? new GZIPInputStream(bytes) : bytes)) {
            int tagId = input.readUnsignedByte();
            if (tagId < Tag.TAG_BYTE || tagId > Tag.TAG_LONG_ARRAY) throw new IOException("Invalid NBT root type " + tagId);
            String rootName = input.readUTF();
            Tag value = TagTypes.getType(tagId).load(input, 0, new NbtAccounter(Long.MAX_VALUE));
            if (input.read() != -1) throw new IOException("Trailing data after NBT root");
            return new EncodedNbt(value, rootName, compressed);
        }
    }

    private static byte[] write(Tag value, String rootName, boolean compressed) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var output = new DataOutputStream(compressed ? new GZIPOutputStream(bytes) : bytes)) {
            output.writeByte(value.getId());
            output.writeUTF(rootName);
            value.write(output);
        }
        return bytes.toByteArray();
    }

    private record EncodedNbt(Tag value, String rootName, boolean compressed) {}
}
