package dev.meldrite.v1201.hook;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.meldrite.v1201.compat.NativePlayerRespawn;
import java.util.Optional;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
public abstract class PlayerRespawnLifecycleMixin {
    @WrapMethod(method = "respawn")
    private ServerPlayer meldrite$respawnLifecycle(ServerPlayer player, boolean alive, Operation<ServerPlayer> original) {
        return NativePlayerRespawn.lifecycle(player, alive, () -> original.call(player, alive));
    }

    // 1.20.1 selects and moves the replacement before this first getWorld call;
    // level properties, dimension packets, world info and native insertion follow it.
    @Inject(method = "respawn", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;level()Lnet/minecraft/world/level/Level;", ordinal = 0), cancellable = true)
    private void meldrite$beforeRespawnPackets(ServerPlayer player, boolean alive, CallbackInfoReturnable<ServerPlayer> result,
            @Local(index = 6) ServerLevel spawnWorld, @Local(index = 7) Optional<Vec3> respawnPosition,
            @Local(index = 8) LocalRef<ServerLevel> destinationWorld, @Local(index = 9) ServerPlayer replacement) {
        destinationWorld.set(NativePlayerRespawn.prepare(replacement, destinationWorld.get(), spawnWorld, respawnPosition));
        if (NativePlayerRespawn.cancelled()) result.setReturnValue(replacement);
    }
}
