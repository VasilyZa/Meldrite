package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeWorldSettings;
import dev.meldrite.v1201.compat.NaturalSpawnSettingsAccess;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.LocalMobCapCalculator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Mixin(LocalMobCapCalculator.class)
public abstract class LocalMobCapSettingsMixin implements NaturalSpawnSettingsAccess {
    @Unique private NativeWorldSettings.SpawnRules meldrite$spawnRules = NativeWorldSettings.SpawnRules.DEFAULT;

    @Override public void meldrite$spawnRules(NativeWorldSettings.SpawnRules rules) {
        meldrite$spawnRules = rules;
    }

    @WrapOperation(method = "canSpawn", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/LocalMobCapCalculator$MobCounts;canSpawn(Lnet/minecraft/world/entity/MobCategory;)Z"), require = 1)
    private boolean meldrite$bindPlayerPopulationLimit(@Coerce Object counts, MobCategory category, Operation<Boolean> original) {
        ((NaturalSpawnSettingsAccess) counts).meldrite$spawnRules(meldrite$spawnRules);
        return original.call(counts, category);
    }
}
