package dev.meldrite.v1201.compat;

import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.stats.StatsCounter;
import net.minecraft.world.entity.player.Player;
import org.bukkit.Bukkit;
import org.bukkit.Statistic;
import org.bukkit.craftbukkit.v1_20_R1.CraftStatistic;
import org.bukkit.event.player.PlayerStatisticIncrementEvent;

/** Coordinates a statistic award with its scoreboard update and direct native counter increments. */
public final class NativeStatisticEvents {
    private static final Set<ResourceLocation> HIGH_FREQUENCY = Set.of(
            Stats.PLAY_TIME, Stats.TOTAL_WORLD_TIME, Stats.TIME_SINCE_DEATH, Stats.TIME_SINCE_REST, Stats.CROUCH_TIME,
            Stats.WALK_ONE_CM, Stats.CROUCH_ONE_CM, Stats.SPRINT_ONE_CM, Stats.WALK_ON_WATER_ONE_CM,
            Stats.FALL_ONE_CM, Stats.CLIMB_ONE_CM, Stats.FLY_ONE_CM, Stats.WALK_UNDER_WATER_ONE_CM,
            Stats.MINECART_ONE_CM, Stats.BOAT_ONE_CM, Stats.PIG_ONE_CM, Stats.HORSE_ONE_CM,
            Stats.AVIATE_ONE_CM, Stats.SWIM_ONE_CM, Stats.STRIDER_ONE_CM);
    private static final ThreadLocal<Award> AWARD = new ThreadLocal<>();
    private static final ThreadLocal<Dispatch> DISPATCH = new ThreadLocal<>();

    private NativeStatisticEvents() { }

    private static boolean requiresEvent(Player player, Stat<?> stat, int amount) {
        return amount > 0 && player instanceof ServerPlayer && NativeEntityExtensions.eventsAvailable()
                && PlayerStatisticIncrementEvent.getHandlerList().getRegisteredListeners().length != 0
                && (stat.getType() != Stats.CUSTOM || !HIGH_FREQUENCY.contains(stat.getValue()));
    }

    /** Null indicates an award that can use the native path without an event scope. */
    public static Award beginAward(ServerPlayer player, Stat<?> stat, int amount) {
        if (!requiresEvent(player, stat, amount)) return null;
        boolean accepted = dispatch(player.getStats(), player, stat, amount);
        return new Award(player.getStats(), player, stat, amount, accepted);
    }

    public static boolean allowIncrement(StatsCounter counter, Player player, Stat<?> stat, int amount) {
        Award current = AWARD.get();
        if (current != null && current.consume(counter, player, stat, amount)) return true;
        return !requiresEvent(player, stat, amount) || dispatch(counter, (ServerPlayer) player, stat, amount);
    }

    private static boolean dispatch(StatsCounter counter, ServerPlayer player, Stat<?> nativeStat, int amount) {
        NativeEntityExtensions.requireThread(player);
        Dispatch previousDispatch = DISPATCH.get();
        for (Dispatch current = previousDispatch; current != null; current = current.previous()) {
            if (current.counter() == counter && current.player() == player && current.statistic() == nativeStat) return true;
        }
        Statistic statistic = NativeStatisticProjection.bukkit(nativeStat);
        // The native statistic projection diagnoses value domains that the Bukkit event cannot express.
        if (statistic == null) return true;
        int previous = counter.getValue(nativeStat);
        int next = (int) Math.min((long) previous + amount, Integer.MAX_VALUE);
        var facade = (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player);
        PlayerStatisticIncrementEvent event;
        switch (statistic.getType()) {
            case UNTYPED -> event = new PlayerStatisticIncrementEvent(facade, statistic, previous, next);
            case ENTITY -> {
                var type = CraftStatistic.getEntityTypeFromStatistic(nativeStat);
                if (type == null) throw new IllegalStateException("STATISTIC_ENTITY_IDENTITY_UNAVAILABLE: " + nativeStat);
                event = new PlayerStatisticIncrementEvent(facade, statistic, previous, next, type);
            }
            case BLOCK, ITEM -> {
                var material = CraftStatistic.getMaterialFromStatistic(nativeStat);
                if (material == null) throw new IllegalStateException("STATISTIC_MATERIAL_IDENTITY_UNAVAILABLE: " + nativeStat);
                event = new PlayerStatisticIncrementEvent(facade, statistic, previous, next, material);
            }
            default -> throw new IllegalStateException("STATISTIC_EVENT_VALUE_DOMAIN_UNSUPPORTED: " + statistic.getType());
        }
        DISPATCH.set(new Dispatch(counter, player, nativeStat, previousDispatch));
        try {
            Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled();
        } finally {
            if (previousDispatch == null) DISPATCH.remove(); else DISPATCH.set(previousDispatch);
        }
    }

    private record Dispatch(StatsCounter counter, ServerPlayer player, Stat<?> statistic, Dispatch previous) { }

    /** Suppresses only the corresponding native increment after the award event has been accepted. */
    public static final class Award implements AutoCloseable {
        private final Award previous;
        private final StatsCounter counter;
        private final Player player;
        private final Stat<?> statistic;
        private final int amount;
        private final boolean accepted;
        private boolean consumed;

        private Award(StatsCounter counter, Player player, Stat<?> statistic, int amount, boolean accepted) {
            this.previous = AWARD.get();
            this.counter = counter;
            this.player = player;
            this.statistic = statistic;
            this.amount = amount;
            this.accepted = accepted;
            AWARD.set(this);
        }

        public boolean accepted() { return accepted; }

        private boolean consume(StatsCounter candidate, Player owner, Stat<?> stat, int increment) {
            if (!accepted || consumed || counter != candidate || player != owner || statistic != stat || amount != increment) return false;
            consumed = true;
            return true;
        }

        @Override public void close() {
            if (previous == null) AWARD.remove(); else AWARD.set(previous);
        }
    }
}
