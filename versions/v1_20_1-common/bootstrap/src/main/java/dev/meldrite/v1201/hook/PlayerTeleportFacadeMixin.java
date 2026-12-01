package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.meldrite.v1201.compat.NativeEntityTeleport;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.RelativeMovement;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayer.class)
public abstract class PlayerTeleportFacadeMixin {
    @WrapMethod(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDFF)V", require = 1)
    private void meldrite$allowWorldEntry(ServerLevel world, double x, double y, double z,
            float yaw, float pitch, Operation<Void> original) {
        if (!NativeEntityTeleport.canEnter(world)) return;
        ServerPlayer player = (ServerPlayer) (Object) this;
        try (var scope = NativeEntityTeleport.beginWorldTransfer(player.serverLevel(), world)) {
            original.call(world, x, y, z, yaw, pitch);
        }
    }

    @WrapMethod(method = "teleportTo(Lnet/minecraft/server/level/ServerLevel;DDDLjava/util/Set;FF)Z", require = 1)
    private boolean meldrite$allowTeleport(ServerLevel world, double x, double y, double z,
            Set<RelativeMovement> movement, float yaw, float pitch, Operation<Boolean> original) {
        if (!NativeEntityTeleport.canEnter(world)) return false;
        ServerPlayer player = (ServerPlayer) (Object) this;
        try (var scope = NativeEntityTeleport.beginWorldTransfer(player.serverLevel(), world)) {
            return original.call(world, x, y, z, movement, yaw, pitch);
        }
    }

    @Inject(method = "setServerLevel", at = @At("TAIL"))
    private void meldrite$rebindWorld(ServerLevel world, CallbackInfo callback) {
        NativeEntityTeleport.playerWorldChanged((ServerPlayer) (Object) this);
    }
}
