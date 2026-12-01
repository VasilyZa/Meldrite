package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativeLimitedRegionEntities;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.chunk.ChunkAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenRegion.class)
public abstract class WorldGenRegionLimitedRegionEntitiesMixin {
    @Inject(method = "addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At("HEAD"), require = 1)
    private void meldrite$guardForeignInsertion(Entity entity, CallbackInfoReturnable<Boolean> callback) {
        if (NativeLimitedRegionEntities.current((WorldGenRegion) (Object) this) == null) {
            NativeLimitedRegionEntities.guardLiveInsertion(entity);
        }
    }

    @WrapOperation(method = "addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/ChunkAccess;addEntity(Lnet/minecraft/world/entity/Entity;)V"),
            require = 1, allow = 1)
    private void meldrite$stageGenerationEntity(ChunkAccess chunk, Entity entity, Operation<Void> original,
            @Share("meldrite$limitedRegionInsertion") LocalRef<Boolean> staged) {
        NativeLimitedRegionEntities current = NativeLimitedRegionEntities.current((WorldGenRegion) (Object) this);
        if (current == null) {
            NativeLimitedRegionEntities.guardLiveInsertion(entity);
            original.call(chunk, entity);
            return;
        }
        // Keep native admission (including Forge's mob veto) and replace only its NBT publication.
        staged.set(current.stage(entity));
    }

    @ModifyReturnValue(method = "addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z", at = @At("RETURN"), require = 1)
    private boolean meldrite$generationInsertionResult(boolean nativeResult,
            @Share("meldrite$limitedRegionInsertion") LocalRef<Boolean> staged) {
        Boolean result = staged.get();
        return result == null ? nativeResult : result;
    }
}
