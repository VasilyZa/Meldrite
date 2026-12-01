package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.meldrite.v1201.compat.NativeWorldSettings;
import dev.meldrite.v1201.compat.NaturalSpawnSettingsAccess;
import net.minecraft.world.entity.MobCategory;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.world.level.LocalMobCapCalculator$MobCounts")
public abstract class PlayerMobCapSettingsMixin implements NaturalSpawnSettingsAccess {
    @Unique private NativeWorldSettings.SpawnRules meldrite$spawnRules = NativeWorldSettings.SpawnRules.DEFAULT;

    @Override public void meldrite$spawnRules(NativeWorldSettings.SpawnRules rules) {
        meldrite$spawnRules = rules;
    }

    @ModifyExpressionValue(method = "canSpawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/MobCategory;getMaxInstancesPerChunk()I"), require = 1)
    private int meldrite$playerPopulationLimit(int nativeLimit, MobCategory category) {
        return meldrite$spawnRules.limit(category, nativeLimit);
    }
}
