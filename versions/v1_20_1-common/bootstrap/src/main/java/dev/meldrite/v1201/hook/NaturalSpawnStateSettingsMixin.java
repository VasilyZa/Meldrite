package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeWorldSettings;
import dev.meldrite.v1201.compat.NaturalSpawnSettingsAccess;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LocalMobCapCalculator;
import net.minecraft.world.level.NaturalSpawner;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(NaturalSpawner.SpawnState.class)
public abstract class NaturalSpawnStateSettingsMixin implements NaturalSpawnSettingsAccess {
    @Shadow @Final private LocalMobCapCalculator localMobCapCalculator;
    @Shadow @Final private int spawnableChunkCount;
    @Unique private NativeWorldSettings.SpawnRules meldrite$spawnRules = NativeWorldSettings.SpawnRules.DEFAULT;

    @Override public void meldrite$spawnRules(NativeWorldSettings.SpawnRules rules) {
        meldrite$spawnRules = rules;
        ((NaturalSpawnSettingsAccess) localMobCapCalculator).meldrite$spawnRules(rules);
    }

    @ModifyVariable(method = "canSpawnForCategory", at = @At("STORE"), ordinal = 0, require = 1)
    private int meldrite$globalPopulationLimit(int nativeLimit, MobCategory category, ChunkPos chunk) {
        int limit = meldrite$spawnRules.limit(category, -1);
        if (limit < 0) return nativeLimit;
        // Vanilla scales the category cap by its 17 by 17 spawning area. Use long arithmetic for API limits.
        long scaled = (long) limit * spawnableChunkCount / (17 * 17);
        return (int) Math.min(Integer.MAX_VALUE, scaled);
    }
}
