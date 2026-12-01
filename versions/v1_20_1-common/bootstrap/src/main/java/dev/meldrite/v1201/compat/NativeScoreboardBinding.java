package dev.meldrite.v1201.compat;

import dev.meldrite.paper.registry.ScoreboardProjection;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.ServerScoreboard;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import org.bukkit.craftbukkit.v1_20_R1.scoreboard.CraftCriteria;
import org.bukkit.craftbukkit.v1_20_R1.scoreboard.CraftScoreboard;
import org.bukkit.craftbukkit.v1_20_R1.scoreboard.CraftScoreboardManager;

public final class NativeScoreboardBinding {
    private static volatile CraftScoreboardManager manager;
    private NativeScoreboardBinding() {}
    public static CraftScoreboardManager create(MinecraftServer server) { return new CraftScoreboardManager(server); }
    public static CraftScoreboardManager current(MinecraftServer server) {
        CraftScoreboardManager value = manager;
        return value == null ? create(server) : value;
    }
    public static void bind(MinecraftServer server) {
        var value = create(server);
        ScoreboardProjection.bind(value, CraftCriteria::fromName);
        manager = value;
    }
    public static CraftScoreboard getPlayerBoard(ServerPlayer player) { return bound().getPlayerBoard(player); }
    public static void setPlayerBoard(ServerPlayer player, org.bukkit.scoreboard.Scoreboard board) { bound().setPlayerBoard(player, board); }

    public static void broadcast(ServerScoreboard board, PlayerList players, Packet<?> packet) {
        var value = manager;
        if (value == null || value.getMainScoreboard().getHandle() != board) players.broadcastAll(packet);
        else value.broadcast(board, packet);
    }

    public static List<ServerPlayer> audience(ServerScoreboard board, PlayerList players) {
        var value = manager;
        if (value == null || value.getMainScoreboard().getHandle() != board) return players.getPlayers();
        return players.getPlayers().stream().filter(player -> value.isAssigned(board, player)).toList();
    }

    public static boolean synchronizeAssignedPlayer(ServerPlayer player) {
        var value = manager;
        if (value == null || value.getPlayerBoard(player) == value.getMainScoreboard()) return false;
        value.synchronizePlayer(player);
        return true;
    }

    public static void removePlayer(ServerPlayer player) {
        var value = manager;
        if (value != null) value.removePlayer(player);
    }

    public static void updateCustomCriteria(Scoreboard board, ObjectiveCriteria criteria, String name, Consumer<Score> update) {
        var value = manager;
        if (value != null) value.updateCustomCriteria(board, criteria, name, update);
    }

    private static CraftScoreboardManager bound() {
        var value = manager;
        if (value == null) throw new IllegalStateException("NATIVE_SCOREBOARD_NOT_BOUND");
        return value;
    }
}
