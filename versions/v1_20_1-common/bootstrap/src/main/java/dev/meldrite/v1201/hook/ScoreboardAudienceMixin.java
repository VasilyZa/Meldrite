package dev.meldrite.v1201.hook;

import dev.meldrite.v1201.compat.NativeScoreboardBinding;
import java.util.List;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(ServerScoreboard.class)
abstract class ScoreboardAudienceMixin {
    @Redirect(method = {
            "onScoreChanged(Lnet/minecraft/world/scores/Score;)V",
            "onPlayerRemoved(Ljava/lang/String;)V",
            "onPlayerScoreRemoved(Ljava/lang/String;Lnet/minecraft/world/scores/Objective;)V",
            "setDisplayObjective(ILnet/minecraft/world/scores/Objective;)V",
            "addPlayerToTeam(Ljava/lang/String;Lnet/minecraft/world/scores/PlayerTeam;)Z",
            "removePlayerFromTeam(Ljava/lang/String;Lnet/minecraft/world/scores/PlayerTeam;)V",
            "onObjectiveChanged(Lnet/minecraft/world/scores/Objective;)V",
            "onTeamAdded(Lnet/minecraft/world/scores/PlayerTeam;)V",
            "onTeamChanged(Lnet/minecraft/world/scores/PlayerTeam;)V",
            "onTeamRemoved(Lnet/minecraft/world/scores/PlayerTeam;)V"
    }, at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;broadcastAll(Lnet/minecraft/network/protocol/Packet;)V"))
    private void meldrite$sendAssigned(PlayerList players, Packet<?> packet) {
        NativeScoreboardBinding.broadcast((ServerScoreboard) (Object) this, players, packet);
    }

    @Redirect(method = {"startTrackingObjective(Lnet/minecraft/world/scores/Objective;)V",
            "stopTrackingObjective(Lnet/minecraft/world/scores/Objective;)V"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/players/PlayerList;getPlayers()Ljava/util/List;"))
    private List<ServerPlayer> meldrite$assignedPlayers(PlayerList players) {
        return NativeScoreboardBinding.audience((ServerScoreboard) (Object) this, players);
    }
}
