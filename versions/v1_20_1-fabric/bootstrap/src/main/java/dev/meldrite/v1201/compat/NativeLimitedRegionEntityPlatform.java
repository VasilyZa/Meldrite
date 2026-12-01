package dev.meldrite.v1201.compat;

import net.minecraft.world.entity.Entity;

/** Vanilla Fabric has no Forge spawn-cancelled mob flag. */
public final class NativeLimitedRegionEntityPlatform {
    private NativeLimitedRegionEntityPlatform() { }
    public static boolean spawnCancelled(Entity entity) { return false; }

    public static void revive(Entity entity) {
        ((NativeLimitedRegionEntityAccess) entity).meldrite$restoreGenerationRemoval();
    }
}
