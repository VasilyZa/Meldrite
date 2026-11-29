package dev.meldrite.remap;

import dev.meldrite.foundation.BuildTarget;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class RemapCache {
    public enum Status { HIT, MISS, REBUILD }
    private record Key(Optional<BuildTarget> target, String plugin, int inputHash) {}
    private final Map<Key, MappingBundle> entries = new ConcurrentHashMap<>();

    /** Legacy cache entries are isolated from target-aware lookups. */
    public Status check(String plugin, MappingBundle mapping, byte[] input) {
        return check(Optional.empty(), plugin, mapping, input);
    }

    public Status check(BuildTarget target, String plugin, MappingBundle mapping, byte[] input) {
        return check(Optional.of(target), plugin, mapping, input);
    }

    private Status check(Optional<BuildTarget> target, String plugin, MappingBundle mapping, byte[] input) {
        Key key = new Key(target, Objects.requireNonNull(plugin), Arrays.hashCode(input));
        MappingBundle previous = entries.put(key, mapping);
        if (previous == null) return Status.MISS;
        return previous.equals(mapping) ? Status.HIT : Status.REBUILD;
    }

    public void invalidate(String plugin) { entries.keySet().removeIf(key -> key.plugin().equals(plugin)); }
}
