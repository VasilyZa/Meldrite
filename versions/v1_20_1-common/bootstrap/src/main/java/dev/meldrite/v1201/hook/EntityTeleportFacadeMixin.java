package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import dev.meldrite.v1201.compat.NativeEntityTeleport;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import dev.meldrite.v1201.compat.NativeEntitySchedulerLifecycle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class EntityTeleportFacadeMixin {
    @Inject(method = "setLevel", at = @At("TAIL"))
    private void meldrite$rebindSameEntity(net.minecraft.world.level.Level world, CallbackInfo callback) {
        NativeEntityTeleport.entityWorldChanged((Entity) (Object) this);
    }
    @WrapOperation(method = {"teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", "changeDimension"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;addDuringTeleport(Lnet/minecraft/world/entity/Entity;)V"), require = 1)
    private void meldrite$rebindBeforeInsertion(ServerLevel world, Entity replacement, Operation<Void> original) {
        NativeEntityTeleport.beforeDimensionInsert((Entity) (Object) this, replacement);
        original.call(world, replacement);
    }

    @WrapMethod(method = "changeDimension")
    private Entity meldrite$finishNativeTransfer(ServerLevel world, Operation<Entity> original) {
        try { return original.call(world); }
        finally { NativeEntitySchedulerLifecycle.dimensionTransferCompleted((Entity) (Object) this); }
    }
}
