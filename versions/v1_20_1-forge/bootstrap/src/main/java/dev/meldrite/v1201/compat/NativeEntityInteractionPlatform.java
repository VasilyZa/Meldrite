package dev.meldrite.v1201.compat;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Defers Bukkit until the actual Forge hook has produced its cancellation decision. */
public final class NativeEntityInteractionPlatform {
    private static final ThreadLocal<NativeEntityInteractionEvents.Attempt> CURRENT = new ThreadLocal<>();

    private NativeEntityInteractionPlatform() { }

    public static void interact(NativeEntityInteractionEvents.Attempt attempt, Runnable action) {
        if (attempt.spectator()) {
            // Vanilla's spectator menu path bypasses the normal Forge interaction hook.
            if (attempt.dispatch(false)) action.run();
            return;
        }
        var previous = CURRENT.get();
        CURRENT.set(attempt);
        try {
            action.run();
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    public static InteractionResult resolve(Player player, Entity entity, InteractionHand hand, Vec3 position,
            InteractionResult forgeResult) {
        var attempt = CURRENT.get();
        if (attempt == null || !attempt.matches(player, entity, hand, position)) return forgeResult;
        boolean accepted = attempt.dispatch(forgeResult != null);
        return forgeResult != null ? forgeResult : accepted ? null : InteractionResult.FAIL;
    }
}
