package dev.meldrite.compat;

import dev.meldrite.foundation.BuildTarget;

import java.util.Objects;
import java.util.Optional;

public interface CompatibilityPack {
    String id();
    String minecraftVersion();
    String profile();
    String targetJarHash();
    /** Older packs without a target match only older, explicitly unscoped contexts. */
    default Optional<BuildTarget> target() { return Optional.empty(); }
    default boolean enabled() { return true; }
    void apply(CompatibilityContext context) throws Exception;
    default void audit(CompatibilityContext context) throws Exception { }
    default void validate() { if (id() == null || id().isBlank()) throw new IllegalArgumentException("pack id must not be blank"); Objects.requireNonNull(minecraftVersion()); Objects.requireNonNull(profile()); }
}
