package dev.meldrite.v1201.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraftforge.event.ForgeEventFactory;

/** Meldrite callers fall outside Forge's fixed native coremod target list. */
public final class NativeMobInitialization {
    private NativeMobInitialization() { }

    public static SpawnGroupData finalizeSpawn(Mob mob, ServerLevelAccessor world,
            DifficultyInstance difficulty, MobSpawnType reason, SpawnGroupData group, CompoundTag tag) {
        return ForgeEventFactory.onFinalizeSpawn(mob, world, difficulty, reason, group, tag);
    }
}
