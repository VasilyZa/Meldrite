package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistry;
import net.minecraftforge.registries.RegistryManager;

/** Reconciles world metadata with the process-owned Forge registry identities. */
final class ForgeWorldRegistries {
    private static final Set<String> SNAPSHOT_FIELDS = Set.of("ids", "aliases", "overrides", "blocked");
    private static final Set<String> ENTRY_FIELDS = Set.of("K", "V");

    private ForgeWorldRegistries() { }

    static void validate(CompoundTag root, Map<ResourceLocation, ForgeRegistry.Snapshot> active, String source) {
        reconcile(root, active, source);
    }

    static CompoundTag reconcileForSave(CompoundTag root, CompoundTag generated, String source) {
        return reconcile(root, readSnapshots(readRegistries(generated, source), source), source);
    }

    static CompoundTag reconcile(CompoundTag root, Map<ResourceLocation, ForgeRegistry.Snapshot> active, String source) {
        CompoundTag registries = readRegistries(root, source);
        Map<ResourceLocation, ForgeRegistry.Snapshot> saved = readSnapshots(registries, source);

        CompoundTag reconciled = new CompoundTag();
        new TreeMap<>(active).forEach((name, snapshot) -> reconciled.put(name.toString(), snapshot.write()));
        var retainedLegacyNames = new LinkedHashMap<ResourceLocation, ResourceLocation>();
        var conflicts = new Conflicts(source);
        for (var entry : saved.entrySet()) {
            // Forge resolves registry legacy names before looking up the saved entry identities.
            ResourceLocation name = RegistryManager.ACTIVE.updateLegacyName(entry.getKey());
            ForgeRegistry.Snapshot snapshot = entry.getValue();
            ForgeRegistry<?> nativeRegistry = RegistryManager.ACTIVE.getRegistry(name);
            ForgeRegistry.Snapshot current = active.get(name);
            if (current == null && nativeRegistry != null) {
                // A change to disableSaving still permits checking the live identities read-only.
                current = nativeRegistry.makeSnapshot();
            }
            String registry = "registry=" + entry.getKey() + " activeRegistry=" + name;
            if (current == null) {
                if (snapshot.ids.isEmpty() && snapshot.aliases.isEmpty()
                        && snapshot.overrides.isEmpty() && snapshot.blocked.isEmpty()) {
                    // Preserve the complete empty registry tag, including any extension metadata.
                    reconciled.put(entry.getKey().toString(), registries.getCompound(entry.getKey().toString()).copy());
                } else {
                    conflicts.add("missing_registry", registry + " savedEntries=" + snapshot.ids.size()
                            + " savedAliases=" + snapshot.aliases.size() + " savedBlocked=" + snapshot.blocked.size()
                            + " required=registry-provider-or-world-data-converter");
                }
                continue;
            }
            // Check every legacy snapshot so Forge's first-wins coalescing cannot hide a conflict.
            compare(snapshot, current, nativeRegistry, registry, conflicts);

            String currentName = name.toString();
            if (!reconciled.contains(currentName)) reconciled.put(currentName, current.write());
            CompoundTag destination = reconciled.getCompound(currentName);

            CompoundTag original = registries.getCompound(entry.getKey().toString());
            if (entry.getKey().equals(name)) {
                copyExtensionMetadata(original, destination);
                preserveEntryMetadata(original, destination, registry, conflicts);
            } else if (hasExtensionMetadata(original)) {
                // Keep opaque extensions at their original path while publishing the canonical name.
                retainedLegacyNames.put(entry.getKey(), name);
            }
        }
        retainedLegacyNames.forEach((legacy, name) -> {
            CompoundTag original = registries.getCompound(legacy.toString());
            CompoundTag retained = original.copy();
            CompoundTag current = reconciled.getCompound(name.toString());
            for (String field : SNAPSHOT_FIELDS) retained.put(field, current.get(field).copy());
            preserveEntryMetadata(original, retained, "registry=" + legacy + " activeRegistry=" + name, conflicts);
            reconciled.put(legacy.toString(), retained);
        });
        conflicts.requireCompatible();
        return reconciled;
    }

    private static CompoundTag readRegistries(CompoundTag root, String source) {
        if (!root.contains("fml")) return new CompoundTag();
        if (!root.contains("fml", Tag.TAG_COMPOUND)) {
            throw invalid(source, "field=fml");
        }
        CompoundTag additional = root.getCompound("fml");
        if (!additional.contains("Registries")) return new CompoundTag();
        if (!additional.contains("Registries", Tag.TAG_COMPOUND)) {
            throw invalid(source, "field=fml.Registries");
        }
        return additional.getCompound("Registries");
    }

    private static Map<ResourceLocation, ForgeRegistry.Snapshot> readSnapshots(CompoundTag registries, String source) {
        var snapshots = new TreeMap<ResourceLocation, ForgeRegistry.Snapshot>();
        for (String name : registries.getAllKeys()) {
            ResourceLocation key = ResourceLocation.tryParse(name);
            if (key == null || !name.equals(key.toString()) || !registries.contains(name, Tag.TAG_COMPOUND)) {
                throw invalid(source, "registry=" + name);
            }
            snapshots.put(key, readSnapshot(registries.getCompound(name), source, name));
        }
        return snapshots;
    }

    private static void compare(ForgeRegistry.Snapshot saved, ForgeRegistry.Snapshot current,
            ForgeRegistry<?> nativeRegistry, String registry, Conflicts conflicts) {
        var savedNames = new HashMap<Integer, ResourceLocation>();
        var activeNames = new HashMap<Integer, ResourceLocation>();
        current.ids.object2IntEntrySet().forEach(entry -> activeNames.put(entry.getIntValue(), entry.getKey()));
        for (var entry : saved.ids.object2IntEntrySet()) {
            ResourceLocation key = entry.getKey();
            int savedId = entry.getIntValue();
            savedNames.put(savedId, key);
            ResourceLocation target = resolveAlias(current, key);
            if (target == null) {
                conflicts.add("missing_entry", registry + " entry=" + key
                        + " savedId=" + savedId + " activeAtSavedId=" + activeNames.get(savedId)
                        + " nativeCallback=MissingMappingsEvent required=explicit-remap-or-world-data-converter");
                continue;
            }
            int activeId = current.ids.getInt(target);
            if (activeId != savedId) {
                conflicts.add("id", registry + " entry=" + key + " activeEntry=" + target + " savedId=" + savedId
                        + " activeId=" + activeId + " activeAtSavedId=" + activeNames.get(savedId)
                        + " references=numeric-registry-codec,ForgeCaps,ModSavedData");
            }
            if (!key.equals(target)) checkAliasLookups(nativeRegistry, key, target, registry, conflicts);
            if (!Objects.equals(saved.overrides.get(key), current.overrides.get(target))) {
                conflicts.add("owner", registry + " entry=" + key + " savedOwner=" + saved.overrides.get(key)
                        + " activeEntry=" + target + " activeOwner=" + current.overrides.get(target));
            }
        }
        for (var entry : saved.overrides.entrySet()) {
            if (saved.ids.containsKey(entry.getKey())) continue;
            ResourceLocation target = resolveAlias(current, entry.getKey());
            if (target == null || !entry.getValue().equals(current.overrides.get(target))) {
                conflicts.add("owner", registry + " entry=" + entry.getKey() + " savedOwner=" + entry.getValue()
                        + " activeEntry=" + target + " activeOwner=" + current.overrides.get(target));
            }
        }
        for (var entry : saved.aliases.entrySet()) {
            ResourceLocation savedTarget = resolveAlias(saved, entry.getKey());
            ResourceLocation activeTarget = resolveAlias(current, entry.getKey());
            ResourceLocation expectedTarget = savedTarget == null ? null : resolveAlias(current, savedTarget);
            // Both saved direct entries and their aliases can have an already active rename.
            if (expectedTarget == null || !expectedTarget.equals(activeTarget)) {
                conflicts.add("alias", registry + " alias=" + entry.getKey() + " savedTarget=" + savedTarget
                        + " expectedTarget=" + expectedTarget + " activeTarget=" + activeTarget);
            } else if (!savedTarget.equals(expectedTarget)) {
                checkAliasLookups(nativeRegistry, entry.getKey(), activeTarget, registry, conflicts);
            }
        }
        for (int id : saved.blocked) {
            ResourceLocation savedName = savedNames.get(id);
            // Forge blocks these IDs before loadIds. Reintroducing an old reservation can move a live entry.
            if (!current.blocked.contains(id) || savedName == null && activeNames.containsKey(id)) {
                conflicts.add("blocked", registry + " blockedId=" + id
                        + " savedEntry=" + savedName + " activeEntry=" + activeNames.get(id)
                        + " active=" + (activeNames.containsKey(id) ? "occupied" : "unreserved"));
            }
        }
    }

    private static <V> void checkAliasLookups(ForgeRegistry<V> registry, ResourceLocation key,
            ResourceLocation target, String context, Conflicts conflicts) {
        if (registry == null || !registry.isLocked()) {
            conflicts.add("alias_lookup", context + " alias=" + key + " target=" + target
                    + " required=locked-active-registry");
            return;
        }
        V value = registry.getRaw(target);
        if (value == null || value != registry.getRaw(key)) {
            conflicts.add("alias_lookup", context + " alias=" + key + " target=" + target + " lookup=raw");
            return;
        }
        if (registry.getID(key) != registry.getID(value)) {
            conflicts.add("alias_lookup", context + " alias=" + key + " target=" + target
                    + " lookup=numeric-by-name required=world-reference-conversion");
        }
        if (registry.tags() != null) {
            // NamespacedWrapper holder lookups and Forge delegates use their own direct-name maps.
            if (registry.getHolder(key).filter(holder -> holder.isBound() && holder.value() == value).isEmpty()) {
                conflicts.add("alias_lookup", context + " alias=" + key + " target=" + target
                        + " lookup=holder required=world-reference-conversion");
            }
            if (registry.getDelegate(key).filter(holder -> holder.isBound() && holder.value() == value).isEmpty()) {
                conflicts.add("alias_lookup", context + " alias=" + key + " target=" + target
                        + " lookup=delegate required=world-reference-conversion");
            }
        }
    }

    private static void copyExtensionMetadata(CompoundTag original, CompoundTag destination) {
        for (String field : original.getAllKeys()) {
            if (!SNAPSHOT_FIELDS.contains(field)) destination.put(field, original.get(field).copy());
        }
    }

    private static boolean hasExtensionMetadata(CompoundTag snapshot) {
        if (snapshot.getAllKeys().stream().anyMatch(field -> !SNAPSHOT_FIELDS.contains(field))) return true;
        for (String field : new String[] {"ids", "aliases", "overrides"}) {
            for (Tag value : snapshot.getList(field, Tag.TAG_COMPOUND)) {
                if (((CompoundTag) value).getAllKeys().stream().anyMatch(key -> !ENTRY_FIELDS.contains(key))) return true;
            }
        }
        return false;
    }

    private static void preserveEntryMetadata(CompoundTag original, CompoundTag destination,
            String registry, Conflicts conflicts) {
        for (String field : new String[] {"ids", "aliases", "overrides"}) {
            ListTag entries = destination.getList(field, Tag.TAG_COMPOUND);
            var indices = new HashMap<ResourceLocation, Integer>();
            for (int index = 0; index < entries.size(); index++) {
                indices.put(new ResourceLocation(entries.getCompound(index).getString("K")), index);
            }
            for (Tag value : original.getList(field, Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag) value;
                if (entry.getAllKeys().stream().allMatch(ENTRY_FIELDS::contains)) continue;
                ResourceLocation key = new ResourceLocation(entry.getString("K"));
                Integer index = indices.get(key);
                CompoundTag current = index == null ? new CompoundTag() : entries.getCompound(index);
                boolean sameValue = field.equals("aliases")
                        ? Objects.equals(ResourceLocation.tryParse(entry.getString("V")),
                                ResourceLocation.tryParse(current.getString("V")))
                        : entry.get("V").equals(current.get("V"));
                if (index == null || !sameValue) {
                    conflicts.add("entry_metadata", registry + " field=" + field + " entry=" + key
                            + " required=mod-aware-registry-metadata-converter");
                } else {
                    // Retain the complete record when its identity and value need no conversion.
                    entries.set(index, entry.copy());
                }
            }
        }
    }

    private static ResourceLocation resolveAlias(ForgeRegistry.Snapshot snapshot, ResourceLocation key) {
        var visited = new HashSet<ResourceLocation>();
        while (!snapshot.ids.containsKey(key)) {
            if (!visited.add(key)) return null;
            key = snapshot.aliases.get(key);
            if (key == null) return null;
        }
        return key;
    }

    private static ForgeRegistry.Snapshot readSnapshot(CompoundTag tag, String source, String registry) {
        for (String field : new String[] {"ids", "aliases", "overrides"}) {
            if (!tag.contains(field) && !field.equals("ids")) continue;
            if (!(tag.get(field) instanceof ListTag entries)) {
                throw invalid(source, "registry=" + registry + " field=" + field);
            }
            var keys = new HashSet<ResourceLocation>();
            var ids = new HashSet<Integer>();
            int valueType = field.equals("ids") ? Tag.TAG_INT : Tag.TAG_STRING;
            for (Tag value : entries) {
                if (!(value instanceof CompoundTag entry) || !entry.contains("K", Tag.TAG_STRING)
                        || !entry.contains("V", valueType)) {
                    throw invalid(source, "registry=" + registry + " field=" + field + " entry=" + value);
                }
                ResourceLocation key = ResourceLocation.tryParse(entry.getString("K"));
                if (key == null || !keys.add(key)) {
                    throw invalid(source, "registry=" + registry + " field=" + field + " key=" + entry.getString("K"));
                }
                if (field.equals("ids") && (entry.getInt("V") < 0 || !ids.add(entry.getInt("V")))) {
                    throw invalid(source, "registry=" + registry + " entry=" + key + " id=" + entry.getInt("V"));
                }
                if (field.equals("aliases") && ResourceLocation.tryParse(entry.getString("V")) == null) {
                    throw invalid(source, "registry=" + registry + " alias=" + key + " target=" + entry.getString("V"));
                }
            }
        }
        if (tag.contains("blocked") && !tag.contains("blocked", Tag.TAG_INT_ARRAY)) {
            throw invalid(source, "registry=" + registry + " field=blocked");
        }
        ForgeRegistry.Snapshot snapshot = ForgeRegistry.Snapshot.read(tag);
        for (int id : snapshot.blocked) {
            // A native MissingFactory can create an entry and reserve that same ID.
            if (id < 0) throw invalid(source, "registry=" + registry + " blockedId=" + id);
        }
        return snapshot;
    }

    private static IllegalStateException invalid(String source, String details) {
        return new IllegalStateException("WORLD_REGISTRY_METADATA_INVALID " + source + " " + details);
    }

    private static final class Conflicts {
        private final String source;
        private final Map<String, Integer> counts = new LinkedHashMap<>();
        private final List<String> details = new ArrayList<>();

        private Conflicts(String source) {
            this.source = source;
        }

        private void add(String kind, String detail) {
            counts.merge(kind, 1, Integer::sum);
            if (details.size() < 16) details.add("kind=" + kind + " " + detail);
        }

        private void requireCompatible() {
            if (counts.isEmpty()) return;
            // STAGING creation and loadIds also invoke Mod callbacks. A dry run cannot isolate their effects.
            throw new IllegalStateException("WORLD_REGISTRY_REMAP_REQUIRED " + source
                    + " scope=process nativePath=GameData.injectSnapshot reasons=" + counts + " details=" + details
                    + " required=mod-aware-world-data-converter-or-coordinated-shared-registry-migration");
        }
    }
}
