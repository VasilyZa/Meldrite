package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.ShieldBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageModifier;

/** Coordinates the native Forge damage hooks with the shared Bukkit modifier pipeline. */
public final class ForgeDamageEvents {
    private static final ThreadLocal<Damage> CURRENT = new ThreadLocal<>();

    private ForgeDamageEvents() { }

    public static boolean damage(LivingEntity entity, DamageSource source, float amount, Operation<Boolean> original) {
        if (!NativeDamageEvents.available(entity)) return original.call(source, amount);
        Damage previous = CURRENT.get();
        Damage frame = new Damage(entity, source);
        CURRENT.set(frame);
        try {
            boolean result = NativeDamageEvents.damage(entity, source, amount, original);
            // Cooldown and Forge attack gates can return before actuallyHurt.
            frame.commitNative();
            return result;
        } finally {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    public static void shield(LivingEntity entity, DamageSource source, ShieldBlockEvent event) {
        Damage frame = current(entity, source);
        if (frame != null && !event.isCanceled()) frame.blocked = event.getBlockedDamage();
    }

    public static float hurt(LivingEntity entity, DamageSource source, float input, float result, boolean cancelled) {
        Damage frame = current(entity, source);
        if (frame == null || frame.decided) return result;
        if (cancelled || result <= 0 && (input > 0 || frame.blocked <= 0)) {
            // Forge's own cancellation retains the native hurt method's result and timing.
            frame.commitNative();
            return result;
        }

        double blocked = frame.blocked;
        EntityDamageEvent event = NativeDamageEvents.living(entity, source, result + blocked,
                value -> -Math.min(Math.max(value, 0), blocked), entity instanceof Player || blocked > 0);
        frame.event = event;
        if (!NativeDamageEvents.accept(entity, source, event)) {
            frame.cancelled = true;
            frame.decided = true;
            frame.pending = null;
            return 0;
        }

        frame.commitNative();
        NativeDamageEvents.applyArmorDamage(entity, source, event);
        NativeDamageEvents.applyResistanceStatistic(entity, source, event);
        // A plugin may allow damage that Forge's original shield completely absorbed.
        return result <= 0 && event.getFinalDamage() > 0 ? (float) event.getDamage() : result;
    }

    public static void defer(LivingEntity entity, Runnable action) {
        Damage frame = current(entity);
        if (frame == null || frame.decided) {
            action.run();
            return;
        }
        if (frame.pending == null) frame.pending = new ArrayList<>();
        frame.pending.add(action);
    }

    public static void shieldDamage(LivingEntity entity, float amount, Operation<Void> original) {
        defer(entity, () -> {
            Damage frame = current(entity);
            float accepted = shieldAmount(frame, amount);
            if (accepted > 0) original.call(entity, accepted);
        });
    }

    public static void shieldHit(LivingEntity entity, LivingEntity attacker, Operation<Void> original) {
        defer(entity, () -> {
            Damage frame = current(entity);
            if (frame == null || frame.event == null || frame.blocking() > 0) original.call(entity, attacker);
        });
    }

    private static float shieldAmount(Damage frame, float original) {
        if (frame == null || frame.event == null) return original;
        double blocked = frame.blocking();
        return Double.compare(blocked, frame.blocked) == 0 ? original : (float) blocked;
    }

    public static boolean cancelled(LivingEntity entity, DamageSource source) {
        Damage frame = current(entity, source);
        return frame != null && frame.cancelled;
    }

    public static boolean shielded(LivingEntity entity, boolean original) {
        Damage frame = current(entity);
        if (frame == null || frame.event == null || frame.cancelled) return original;
        EntityDamageEvent event = frame.event;
        return frame.blocking() > 0 && event.getDamage() + event.getDamage(DamageModifier.HARD_HAT)
                - frame.blocking() <= 0;
    }

    public static float blockedDamage(LivingEntity entity, float original) {
        Damage frame = current(entity);
        return frame == null || frame.event == null || frame.cancelled ? original : (float) frame.blocking();
    }

    public static boolean equipmentApplied(LivingEntity entity, DamageSource source) {
        return NativeDamageEvents.active(entity, source) != null;
    }

    private static Damage current(LivingEntity entity, DamageSource source) {
        Damage frame = current(entity);
        return frame != null && frame.source == source ? frame : null;
    }

    private static Damage current(LivingEntity entity) {
        Damage frame = CURRENT.get();
        return frame != null && frame.entity == entity ? frame : null;
    }

    private static final class Damage {
        private final LivingEntity entity;
        private final DamageSource source;
        private List<Runnable> pending;
        private EntityDamageEvent event;
        private float blocked;
        private boolean decided;
        private boolean cancelled;

        private Damage(LivingEntity entity, DamageSource source) {
            this.entity = entity;
            this.source = source;
        }

        private double blocking() {
            return event.isApplicable(DamageModifier.BLOCKING) ? -event.getDamage(DamageModifier.BLOCKING) : 0;
        }

        private void commitNative() {
            if (decided) return;
            decided = true;
            List<Runnable> actions = pending;
            pending = null;
            if (actions != null) actions.forEach(Runnable::run);
        }
    }
}
