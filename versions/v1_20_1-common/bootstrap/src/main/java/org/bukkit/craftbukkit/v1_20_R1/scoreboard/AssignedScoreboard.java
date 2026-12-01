package org.bukkit.craftbukkit.v1_20_R1.scoreboard;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;

/** Native state with the same packet events as ServerScoreboard, scoped to its assigned players. */
final class AssignedScoreboard extends Scoreboard {
    private final CraftScoreboardManager manager;
    private final Set<Objective> displayed = new HashSet<>();

    AssignedScoreboard(CraftScoreboardManager manager) { this.manager = manager; }
    private void send(Packet<?> packet) { manager.broadcast(this, packet); }

    @Override public void onScoreChanged(Score score) {
        super.onScoreChanged(score);
        if (displayed.contains(score.getObjective())) send(ScoreboardPackets.score(score));
    }

    @Override public void onPlayerRemoved(String player) {
        super.onPlayerRemoved(player);
        send(new ClientboundSetScorePacket(ServerScoreboard.Method.REMOVE, null, player, 0));
    }

    @Override public void onPlayerScoreRemoved(String player, Objective objective) {
        super.onPlayerScoreRemoved(player, objective);
        if (displayed.contains(objective)) {
            send(new ClientboundSetScorePacket(ServerScoreboard.Method.REMOVE, objective.getName(), player, 0));
        }
    }

    @Override public void setDisplayObjective(int slot, Objective objective) {
        var previous = getDisplayObjective(slot);
        super.setDisplayObjective(slot, objective);
        if (previous == objective) return;
        if (previous != null && !ScoreboardPackets.displayed(this).contains(previous) && displayed.remove(previous)) {
            send(new ClientboundSetObjectivePacket(previous, 1));
        }
        if (objective != null && displayed.add(objective)) {
            ScoreboardPackets.objective(this, objective).forEach(this::send);
        } else {
            send(new ClientboundSetDisplayObjectivePacket(slot, objective));
        }
    }

    @Override public void onObjectiveChanged(Objective objective) {
        super.onObjectiveChanged(objective);
        if (displayed.contains(objective)) send(new ClientboundSetObjectivePacket(objective, 2));
    }

    @Override public void onObjectiveRemoved(Objective objective) {
        super.onObjectiveRemoved(objective);
        if (displayed.remove(objective)) send(new ClientboundSetObjectivePacket(objective, 1));
    }

    @Override public boolean addPlayerToTeam(String player, PlayerTeam team) {
        if (!super.addPlayerToTeam(player, team)) return false;
        send(ClientboundSetPlayerTeamPacket.createPlayerPacket(team, player, ClientboundSetPlayerTeamPacket.Action.ADD));
        return true;
    }

    @Override public void removePlayerFromTeam(String player, PlayerTeam team) {
        super.removePlayerFromTeam(player, team);
        send(ClientboundSetPlayerTeamPacket.createPlayerPacket(team, player, ClientboundSetPlayerTeamPacket.Action.REMOVE));
    }

    @Override public void onTeamAdded(PlayerTeam team) {
        super.onTeamAdded(team);
        send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team, true));
    }

    @Override public void onTeamChanged(PlayerTeam team) {
        super.onTeamChanged(team);
        send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team, false));
    }

    @Override public void onTeamRemoved(PlayerTeam team) {
        super.onTeamRemoved(team);
        send(ClientboundSetPlayerTeamPacket.createRemovePacket(team));
    }
}
