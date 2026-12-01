package dev.meldrite.v1201.compat;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;

/** NBT staging must honour the same Forge veto as WorldGenRegion insertion. */
public final class NativeLimitedRegionEntityPlatform {
    private NativeLimitedRegionEntityPlatform() { }
    public static boolean spawnCancelled(Entity entity) {
        return entity instanceof Mob mob && mob.isSpawnCancelled();
    }

    public static void revive(Entity entity) {
        entity.revive();
    }
}
