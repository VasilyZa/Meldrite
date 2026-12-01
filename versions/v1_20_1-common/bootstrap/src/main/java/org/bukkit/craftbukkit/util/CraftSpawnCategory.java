package org.bukkit.craftbukkit.util;

import dev.meldrite.v1201.compat.NativeSpawnCategoryProjection;
import java.util.Locale;
import net.minecraft.world.entity.MobCategory;
import org.bukkit.entity.SpawnCategory;

/** Lossless Bukkit/Mojmap mapping, including Forge's extensible native categories. */
public final class CraftSpawnCategory {
    private CraftSpawnCategory() {}
    public static boolean isValidForLimits(SpawnCategory category) {
        return category != null && category != SpawnCategory.MISC && toNMS(category).getMaxInstancesPerChunk() >= 0;
    }
    public static String getConfigNameSpawnLimit(SpawnCategory category) {
        return switch (category) {
            case MONSTER -> "spawn-limits.monsters"; case ANIMAL -> "spawn-limits.animals"; case WATER_ANIMAL -> "spawn-limits.water-animals";
            case WATER_AMBIENT -> "spawn-limits.water-ambient"; case WATER_UNDERGROUND_CREATURE -> "spawn-limits.water-underground-creature";
            case AMBIENT -> "spawn-limits.ambient"; case AXOLOTL -> "spawn-limits.axolotls";
            default -> "spawn-limits." + configKey(category);
        };
    }
    public static String getConfigNameTicksPerSpawn(SpawnCategory category) {
        return switch (category) {
            case MONSTER -> "ticks-per.monster-spawns"; case ANIMAL -> "ticks-per.animal-spawns"; case WATER_ANIMAL -> "ticks-per.water-spawns";
            case WATER_AMBIENT -> "ticks-per.water-ambient-spawns"; case WATER_UNDERGROUND_CREATURE -> "ticks-per.water-underground-creature-spawns";
            case AMBIENT -> "ticks-per.ambient-spawns"; case AXOLOTL -> "ticks-per.axolotl-spawns";
            default -> "ticks-per." + configKey(category) + "-spawns";
        };
    }
    public static long getDefaultTicksPerSpawn(SpawnCategory category) { return toNMS(category).isPersistent() ? 400L : 1L; }
    public static SpawnCategory toBukkit(MobCategory category) {
        return NativeSpawnCategoryProjection.category(category);
    }
    public static MobCategory toNMS(SpawnCategory category) {
        return NativeSpawnCategoryProjection.category(category);
    }

    private static String configKey(SpawnCategory category) {
        if (!isValidForLimits(category)) throw new IllegalArgumentException("No spawn setting for " + category);
        return category.name().toLowerCase(Locale.ROOT);
    }
}
