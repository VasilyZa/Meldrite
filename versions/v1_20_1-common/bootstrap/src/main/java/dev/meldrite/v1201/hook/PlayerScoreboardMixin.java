package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeScoreboardBinding;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerList.class)
abstract class PlayerScoreboardMixin {
    @Inject(method = "updateEntireScoreboard(Lnet/minecraft/server/ServerScoreboard;Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("HEAD"), cancellable = true)
    private void meldrite$assignedScoreboard(ServerScoreboard board, ServerPlayer player, CallbackInfo callback) {
        if (NativeScoreboardBinding.synchronizeAssignedPlayer(player)) callback.cancel();
    }

    @Inject(method = "respawn(Lnet/minecraft/server/level/ServerPlayer;Z)Lnet/minecraft/server/level/ServerPlayer;", at = @At("RETURN"))
    private void meldrite$restoreScoreboard(ServerPlayer oldPlayer, boolean alive, CallbackInfoReturnable<ServerPlayer> callback) {
        NativeScoreboardBinding.synchronizeAssignedPlayer(callback.getReturnValue());
    }

    @Inject(method = "remove(Lnet/minecraft/server/level/ServerPlayer;)V", at = @At("TAIL"))
    private void meldrite$forgetScoreboard(ServerPlayer player, CallbackInfo callback) {
        NativeScoreboardBinding.removePlayer(player);
    }
}
