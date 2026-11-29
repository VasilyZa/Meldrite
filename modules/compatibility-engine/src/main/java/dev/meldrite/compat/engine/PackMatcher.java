package dev.meldrite.compat.engine;

import dev.meldrite.compat.CompatibilityContext;
import dev.meldrite.compat.CompatibilityPack;

public final class PackMatcher {
    public enum Result { MATCH, NOT_APPLICABLE, SKIPPED }
    public Result match(CompatibilityPack pack, CompatibilityContext context) {
        pack.validate();
        if (!pack.enabled()) return Result.SKIPPED;
        var target = pack.target();
        if (target.isPresent() && !target.get().minecraftVersion().equals(pack.minecraftVersion())) {
            throw new IllegalArgumentException("Compatibility pack target does not match its Minecraft version: " + pack.id());
        }
        if (!target.equals(context.target()) || !pack.minecraftVersion().equals(context.minecraftVersion()) || !pack.profile().equals(context.profile()) || !pack.targetJarHash().equals(context.jarHash())) return Result.NOT_APPLICABLE;
        return Result.MATCH;
    }
}
