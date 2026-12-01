package dev.meldrite.v1201.compat;

import java.util.function.BooleanSupplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent.Cause;

/** Carries the initiating API or command context through the loader's native game-mode hook. */
public final class NativeGameModeChanges {
    private static final ThreadLocal<Context> CONTEXT = new ThreadLocal<>();

    private NativeGameModeChanges() { }

    public static boolean withCause(ServerPlayer player, Cause cause, CommandSourceStack source, BooleanSupplier action) {
        Context previous = CONTEXT.get();
        CONTEXT.set(new Context(player, cause, source));
        try {
            return action.getAsBoolean();
        } finally {
            if (previous == null) CONTEXT.remove(); else CONTEXT.set(previous);
        }
    }

    public static boolean dispatch(ServerPlayer player, GameType requested) {
        NativeEntityExtensions.requireThread(player);
        Context context = CONTEXT.get();
        if (context != null && context.player() != player) context = null;
        Cause cause = context == null ? Cause.UNKNOWN : context.cause();
        CommandSourceStack source = context == null ? null : context.source();
        var event = new PlayerGameModeChangeEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                GameMode.getByValue(requested.getId()), cause,
                source == null ? null : net.kyori.adventure.text.Component.empty());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() && source != null && event.cancelMessage() != null) {
            var message = NativeChatMessage.text(event.cancelMessage());
            source.sendSuccess(() -> message, cause == Cause.COMMAND);
        }
        return !event.isCancelled();
    }

    private record Context(ServerPlayer player, Cause cause, CommandSourceStack source) { }
}
