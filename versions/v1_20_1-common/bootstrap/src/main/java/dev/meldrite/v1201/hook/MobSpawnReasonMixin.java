package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntitySpawnEvents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.level.ServerLevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Mob.class)
public abstract class MobSpawnReasonMixin {
    @Inject(method = "finalizeSpawn", at = @At("HEAD"), require = 1)
    private void meldrite$rememberSpawnReason(ServerLevelAccessor world, DifficultyInstance difficulty,
            MobSpawnType type, SpawnGroupData data, CompoundTag tag, CallbackInfoReturnable<SpawnGroupData> callback) {
        NativeEntitySpawnEvents.remember((Mob) (Object) this, type);
    }
}
