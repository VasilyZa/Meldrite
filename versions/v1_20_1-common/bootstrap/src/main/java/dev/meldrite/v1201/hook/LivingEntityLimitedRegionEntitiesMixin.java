package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.nbt.Tag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LivingEntity.class)
public abstract class LivingEntityLimitedRegionEntitiesMixin {
    @WrapOperation(method = "stopRiding", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/LivingEntity;dismountVehicle(Lnet/minecraft/world/entity/Entity;)V"),
            require = 1, allow = 1)
    private void meldrite$isolateGenerationDismountPosition(LivingEntity entity, Entity vehicle, Operation<Void> original) {
        // The native relationship change and Forge veto have already run. Detached NBT has no world landing step.
        if (!NativeLimitedRegionEntities.guardRelation(entity, vehicle)) original.call(entity, vehicle);
    }

    @WrapOperation(method = "addAdditionalSaveData", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/world/entity/ai/Brain;serializeStart(Lcom/mojang/serialization/DynamicOps;)Lcom/mojang/serialization/DataResult;"),
            require = 1, allow = 1)
    private DataResult<Tag> meldrite$requireCompleteGenerationBrain(Brain<?> brain, DynamicOps<Tag> ops,
            Operation<DataResult<Tag>> original) {
        DataResult<Tag> result = original.call(brain, ops);
        var error = result.error();
        if (NativeLimitedRegionEntities.owner((Entity) (Object) this) != null && error.isPresent()) {
            NativeLimitedRegionEntities.failSerialization("Brain " + error.get().message());
        }
        return result;
    }
}
