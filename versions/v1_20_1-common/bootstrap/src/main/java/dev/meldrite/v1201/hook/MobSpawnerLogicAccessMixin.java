package dev.meldrite.v1201.hook;

import net.minecraft.util.random.SimpleWeightedRandomList;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.SpawnData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(BaseSpawner.class)
public interface MobSpawnerLogicAccessMixin {
    @Accessor("spawnDelay") int meldrite$spawnDelay();
    @Accessor("spawnDelay") void meldrite$spawnDelay(int value);
    @Accessor("minSpawnDelay") int meldrite$minSpawnDelay();
    @Accessor("minSpawnDelay") void meldrite$minSpawnDelay(int value);
    @Accessor("maxSpawnDelay") int meldrite$maxSpawnDelay();
    @Accessor("maxSpawnDelay") void meldrite$maxSpawnDelay(int value);
    @Accessor("spawnCount") int meldrite$spawnCount();
    @Accessor("spawnCount") void meldrite$spawnCount(int value);
    @Accessor("maxNearbyEntities") int meldrite$maxNearbyEntities();
    @Accessor("maxNearbyEntities") void meldrite$maxNearbyEntities(int value);
    @Accessor("requiredPlayerRange") int meldrite$requiredPlayerRange();
    @Accessor("requiredPlayerRange") void meldrite$requiredPlayerRange(int value);
    @Accessor("spawnRange") int meldrite$spawnRange();
    @Accessor("spawnRange") void meldrite$spawnRange(int value);
    @Accessor("nextSpawnData") SpawnData meldrite$spawnEntry();
    @Accessor("nextSpawnData") void meldrite$spawnEntry(SpawnData value);
    @Accessor("spawnPotentials") SimpleWeightedRandomList<SpawnData> meldrite$spawnPotentials();
    @Accessor("spawnPotentials") void meldrite$spawnPotentials(SimpleWeightedRandomList<SpawnData> value);
    @Accessor("displayEntity") void meldrite$renderedEntity(net.minecraft.world.entity.Entity value);
    @Invoker("isNearPlayer") boolean meldrite$isPlayerInRange(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos);
    @Invoker("delay") void meldrite$updateSpawns(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos);
    @Invoker("setNextSpawnData") void meldrite$setSpawnEntry(net.minecraft.world.level.Level world, net.minecraft.core.BlockPos pos, SpawnData entry);
}
