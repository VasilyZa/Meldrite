package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityInLevelCallback;

/** Keeps unrecognised fields when a detached entity's recognised data changes. */
final class NativeLimitedRegionEntityNbt {
    private NativeLimitedRegionEntityNbt() { }

    private record HandoffTag(ResourceLocation type, UUID uuid, int parent, List<Integer> passengers) { }

    record HandoffNode(Entity entity, UUID uuid, int id, EntityType<?> type, Entity vehicle,
            List<Entity> passengers) {
        void requirePending(Level level) {
            if (entity.level() != level || entity.isRemoved() || entity.getType() != type
                    || !uuid.equals(entity.getUUID()) || entity.getId() != id
                    || NativeLimitedRegionEntities.owner(entity) != null
                    || !(entity instanceof NativeLimitedRegionEntityAccess access)
                    || access.meldrite$generationLevelCallback() != EntityInLevelCallback.NULL
                    || NativeEntityExtensions.state(entity).meldrite$isTracked()) {
                throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_NODE_NO_LONGER_PENDING " + uuid);
            }
            NativeLimitedRegionEntities.guardLiveInsertion(entity);
            if (entity.getVehicle() != vehicle || !sameEntities(entity.getPassengers(), passengers)
                    || (vehicle != null && (vehicle.level() != level || vehicle.isRemoved()
                    || !vehicle.getPassengers().contains(entity)))) {
                throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_GRAPH_CHANGED " + uuid);
            }
            for (Entity passenger : passengers) {
                if (passenger.getVehicle() != entity) {
                    throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_BACKLINK_CHANGED " + uuid);
                }
            }
        }
    }

    static List<HandoffNode> prepareHandoff(List<? extends Tag> tags, Level level,
            Supplier<Stream<Entity>> decoder) {
        List<HandoffTag> expected = new ArrayList<>();
        for (Tag tag : tags) {
            if (!(tag instanceof CompoundTag compound)) {
                throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_INVALID_ROOT");
            }
            captureHandoffTag(compound, -1, expected, 0);
        }
        // The native stream may emit several passengers in one tryAdvance and swallow decode failures.
        // Materialise with forEach so all native decode and mount callbacks finish before admission.
        List<Entity> decoded = new ArrayList<>(expected.size());
        try (Stream<Entity> stream = decoder.get()) {
            stream.sequential().forEachOrdered(decoded::add);
        }
        if (decoded.size() != expected.size()) {
            throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_INCOMPLETE_DECODE expected="
                    + expected.size() + " decoded=" + decoded.size());
        }
        List<HandoffNode> result = new ArrayList<>(decoded.size());
        Set<UUID> uuids = new HashSet<>();
        Set<Integer> ids = new HashSet<>();
        Map<Entity, Boolean> identities = new IdentityHashMap<>();
        for (int index = 0; index < decoded.size(); index++) {
            Entity entity = Objects.requireNonNull(decoded.get(index), "decoded entity");
            HandoffTag input = expected.get(index);
            if (!input.type.equals(EntityType.getKey(entity.getType()))
                    || (input.uuid != null && !input.uuid.equals(entity.getUUID()))
                    || !uuids.add(entity.getUUID()) || !ids.add(entity.getId())
                    || identities.put(entity, Boolean.TRUE) != null) {
                throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_DECODE_IDENTITY_CHANGED " + index);
            }
            List<Entity> passengers = new ArrayList<>(input.passengers.size());
            for (int child : input.passengers) passengers.add(decoded.get(child));
            result.add(new HandoffNode(entity, entity.getUUID(), entity.getId(), entity.getType(),
                    input.parent < 0 ? null : decoded.get(input.parent), List.copyOf(passengers)));
        }
        for (HandoffNode node : result) node.requirePending(level);
        return List.copyOf(result);
    }

    private static int captureHandoffTag(CompoundTag tag, int parent, List<HandoffTag> result, int depth) {
        ResourceLocation type = ResourceLocation.tryParse(tag.getString("id"));
        if (depth > 128 || type == null) {
            throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_INVALID_NBT_TREE");
        }
        List<Integer> children = new ArrayList<>();
        int index = result.size();
        result.add(new HandoffTag(type, tag.hasUUID("UUID") ? tag.getUUID("UUID") : null, parent, children));
        Tag raw = tag.get("Passengers");
        if (raw != null) {
            if (!(raw instanceof ListTag passengers)
                    || (!passengers.isEmpty() && passengers.getElementType() != Tag.TAG_COMPOUND)) {
                throw new IllegalStateException("GENERATION_ENTITY_HANDOFF_INVALID_PASSENGER_NBT");
            }
            for (int child = 0; child < passengers.size(); child++) {
                children.add(captureHandoffTag(passengers.getCompound(child), index, result, depth + 1));
            }
        }
        return index;
    }

    private static boolean sameEntities(List<Entity> actual, List<Entity> expected) {
        if (actual.size() != expected.size()) return false;
        for (int index = 0; index < actual.size(); index++) {
            if (actual.get(index) != expected.get(index)) return false;
        }
        return true;
    }

    static Map<Entity, CompoundTag> saveTree(Entity entity) {
        Map<Entity, List<Entity>> graph = new IdentityHashMap<>();
        capture(entity, graph, 0);
        CompoundTag result = new CompoundTag();
        if (!entity.saveAsPassenger(result)) {
            throw new IllegalStateException("GENERATION_ENTITY_SERIALIZATION_REJECTED " + entity.getUUID());
        }
        Map<Entity, CompoundTag> nodes = new IdentityHashMap<>();
        unpack(entity, result, graph, nodes, 0);
        for (var node : graph.entrySet()) {
            if (!node.getKey().getPassengers().equals(node.getValue())) {
                throw new IllegalStateException("GENERATION_ENTITY_GRAPH_CHANGED_DURING_SAVE");
            }
        }
        return nodes;
    }

    private static void capture(Entity entity, Map<Entity, List<Entity>> graph, int depth) {
        if (depth > 128 || graph.put(entity, List.copyOf(entity.getPassengers())) != null) {
            throw new IllegalStateException("GENERATION_ENTITY_INVALID_SAVE_GRAPH");
        }
        for (Entity passenger : graph.get(entity)) capture(passenger, graph, depth + 1);
    }

    private static void unpack(Entity entity, CompoundTag tag, Map<Entity, List<Entity>> graph,
            Map<Entity, CompoundTag> nodes, int depth) {
        if (depth > 128 || !tag.hasUUID("UUID") || !entity.getUUID().equals(tag.getUUID("UUID"))
                || !tag.getString("id").equals(net.minecraft.world.entity.EntityType.getKey(entity.getType()).toString())) {
            throw new IllegalStateException("GENERATION_ENTITY_SERIALIZED_IDENTITY_CHANGED");
        }
        List<Entity> expected = graph.get(entity);
        Tag rawPassengers = tag.get("Passengers");
        if (rawPassengers != null && !(rawPassengers instanceof ListTag)) {
            throw new IllegalStateException("GENERATION_ENTITY_INVALID_SERIALIZED_PASSENGERS");
        }
        ListTag passengers = rawPassengers == null ? new ListTag() : (ListTag) rawPassengers;
        if ((!passengers.isEmpty() && passengers.getElementType() != Tag.TAG_COMPOUND)
                || passengers.size() != expected.size()) {
            throw new IllegalStateException("GENERATION_ENTITY_SERIALIZED_PASSENGER_MISMATCH");
        }
        CompoundTag node = tag.copy();
        node.remove("Passengers");
        nodes.put(entity, node);
        for (int index = 0; index < expected.size(); index++) {
            unpack(expected.get(index), passengers.getCompound(index), graph, nodes, depth + 1);
        }
    }

    static CompoundTag merge(CompoundTag original, CompoundTag baseline, CompoundTag current) {
        CompoundTag result = original.copy();
        var keys = new LinkedHashSet<>(baseline.getAllKeys());
        keys.addAll(current.getAllKeys());
        for (String key : keys) {
            Tag before = baseline.get(key);
            Tag after = current.get(key);
            if (Objects.equals(before, after)) continue;
            if (after == null) {
                Tag raw = original.get(key);
                if ((raw instanceof CompoundTag || raw instanceof ListTag) && !Objects.equals(raw, before)) {
                    throw new IllegalStateException("GENERATION_ENTITY_AMBIGUOUS_NBT_REMOVAL " + key);
                }
                result.remove(key);
            } else {
                result.put(key, mergeValue(original.get(key), before, after, key));
            }
        }
        return result;
    }

    private static Tag mergeValue(Tag original, Tag before, Tag after, String path) {
        if (original == null || Objects.equals(original, before)) return after.copy();
        if (original instanceof CompoundTag raw && after instanceof CompoundTag current
                && (before == null || before instanceof CompoundTag)) {
            return merge(raw, before == null ? new CompoundTag() : (CompoundTag) before, current);
        }
        // A normalised list may have lost unknown fields or entries while loading.
        // Changing it cannot establish which raw entries the new list replaces.
        if (original instanceof CompoundTag || after instanceof CompoundTag
                || original instanceof ListTag || after instanceof ListTag) {
            throw new IllegalStateException("GENERATION_ENTITY_AMBIGUOUS_NBT_UPDATE " + path);
        }
        return after.copy();
    }
}
