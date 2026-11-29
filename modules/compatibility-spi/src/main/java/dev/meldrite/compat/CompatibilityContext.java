package dev.meldrite.compat;

import dev.meldrite.foundation.BuildTarget;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public record CompatibilityContext(String minecraftVersion, String profile, String jarHash, Map<String, Object> attributes) {
    private static final String TARGET_ATTRIBUTE = "meldrite.target";

    public CompatibilityContext {
        Objects.requireNonNull(minecraftVersion); Objects.requireNonNull(profile); Objects.requireNonNull(jarHash);
        attributes = Map.copyOf(attributes);
        Object value = attributes.get(TARGET_ATTRIBUTE);
        if (value != null && (!(value instanceof BuildTarget target) || !target.minecraftVersion().equals(minecraftVersion))) {
            throw new IllegalArgumentException("Invalid compatibility context target");
        }
    }

    public CompatibilityContext(BuildTarget target, String profile, String jarHash, Map<String, Object> attributes) {
        this(target.minecraftVersion(), profile, jarHash, withTarget(attributes, target));
    }

    public Optional<BuildTarget> target() {
        return Optional.ofNullable((BuildTarget) attributes.get(TARGET_ATTRIBUTE));
    }

    private static Map<String, Object> withTarget(Map<String, Object> attributes, BuildTarget target) {
        var scoped = new HashMap<>(attributes);
        if (scoped.containsKey(TARGET_ATTRIBUTE) && !target.equals(scoped.get(TARGET_ATTRIBUTE))) {
            throw new IllegalArgumentException("Conflicting compatibility context target");
        }
        scoped.put(TARGET_ATTRIBUTE, target);
        return scoped;
    }
}
