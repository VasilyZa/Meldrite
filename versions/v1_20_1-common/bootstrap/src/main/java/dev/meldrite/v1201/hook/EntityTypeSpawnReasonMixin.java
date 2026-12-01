package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeEntitySpawnEvents;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityType.class)
public abstract class EntityTypeSpawnReasonMixin {
    @Inject(method = "create(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/nbt/CompoundTag;Ljava/util/function/Consumer;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/MobSpawnType;ZZ)Lnet/minecraft/world/entity/Entity;",
            at = @At("RETURN"), require = 1)
    private void meldrite$rememberSpawnReason(ServerLevel world, CompoundTag tag, Consumer<?> consumer,
            BlockPos position, MobSpawnType type, boolean align, boolean invert, CallbackInfoReturnable<Entity> callback) {
        NativeEntitySpawnEvents.remember(callback.getReturnValue(), type);
    }
}
