package org.bukkit.craftbukkit.v1_20_R1.scoreboard;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;

final class ScoreboardPackets {
    private ScoreboardPackets() { }

    static Set<Objective> displayed(Scoreboard board) {
        var objectives = new LinkedHashSet<Objective>();
        for (int slot = 0; slot < Scoreboard.DISPLAY_SLOTS; slot++) {
            var objective = board.getDisplayObjective(slot);
            if (objective != null) objectives.add(objective);
        }
        return objectives;
    }

    static List<Packet<?>> clear(Scoreboard board) {
        var packets = new ArrayList<Packet<?>>();
        for (var objective : displayed(board)) packets.add(new ClientboundSetObjectivePacket(objective, 1));
        for (var team : board.getPlayerTeams()) packets.add(ClientboundSetPlayerTeamPacket.createRemovePacket(team));
        return packets;
    }

    static List<Packet<?>> snapshot(Scoreboard board) {
        var packets = new ArrayList<Packet<?>>();
        for (var team : board.getPlayerTeams()) packets.add(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(team, true));
        for (var objective : displayed(board)) packets.addAll(objective(board, objective));
        return packets;
    }

    static List<Packet<?>> objective(Scoreboard board, Objective objective) {
        var packets = new ArrayList<Packet<?>>();
        packets.add(new ClientboundSetObjectivePacket(objective, 0));
        for (int slot = 0; slot < Scoreboard.DISPLAY_SLOTS; slot++) {
            if (board.getDisplayObjective(slot) == objective) packets.add(new ClientboundSetDisplayObjectivePacket(slot, objective));
        }
        for (var score : board.getPlayerScores(objective)) packets.add(score(score));
        return packets;
    }

    static ClientboundSetScorePacket score(Score score) {
        return new ClientboundSetScorePacket(ServerScoreboard.Method.CHANGE,
                score.getObjective().getName(), score.getOwner(), score.getScore());
    }
}
