package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.meldrite.v1201.compat.NativeWorldSettings;
import dev.meldrite.v1201.compat.NaturalSpawnSettingsAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NaturalSpawner.class)
public abstract class NaturalSpawnSettingsMixin {
    @Inject(method = "spawnForChunk", at = @At("HEAD"), require = 1)
    private static void meldrite$bindSpawnRules(ServerLevel world, LevelChunk chunk, NaturalSpawner.SpawnState state,
                                               boolean friendlies, boolean enemies, boolean persistent, CallbackInfo callback) {
        ((NaturalSpawnSettingsAccess) state).meldrite$spawnRules(NativeWorldSettings.spawnRules(world));
    }

    @WrapOperation(method = "spawnForChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/MobCategory;isPersistent()Z"), require = 1)
    private static boolean meldrite$customSpawnInterval(MobCategory category, Operation<Boolean> original,
                                                       ServerLevel world, LevelChunk chunk, NaturalSpawner.SpawnState state,
                                                       boolean friendlies, boolean enemies, boolean persistent) {
        boolean nativePersistent = original.call(category);
        return NativeWorldSettings.spawnRules(world).ticks(category) < 0 && nativePersistent;
    }

    @WrapOperation(method = "spawnForChunk", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/NaturalSpawner$SpawnState;canSpawnForCategory(Lnet/minecraft/world/entity/MobCategory;Lnet/minecraft/world/level/ChunkPos;)Z"), require = 1)
    private static boolean meldrite$spawnInterval(NaturalSpawner.SpawnState state, MobCategory category, ChunkPos position,
                                                 Operation<Boolean> original, ServerLevel world, LevelChunk chunk,
                                                 NaturalSpawner.SpawnState enclosingState, boolean friendlies, boolean enemies,
                                                 boolean persistent) {
        long interval = NativeWorldSettings.spawnRules(world).ticks(category);
        if (interval == 0 || interval > 0 && world.getGameTime() % interval != 0) return false;
        return original.call(state, category, position);
    }
}
