package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.ThrownPotion;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.potion.CraftPotionUtil;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent.Action;
import org.bukkit.event.entity.EntityPotionEffectEvent.Cause;

/** Coordinates effect changes at the existing native mutation boundaries. */
public final class NativeEffectEvents {
    private record CauseScope(LivingEntity entity, Cause cause, CauseScope previous) { }
    private record Decision(boolean allowed, boolean override) { }
    private record Entry(MobEffect type, MobEffectInstance effect) { }
    private static final ThreadLocal<CauseScope> CAUSES = new ThreadLocal<>();
    private static final ThreadLocal<Map<LivingEntity, Set<MobEffect>>> CALLBACKS = new ThreadLocal<>();

    private NativeEffectEvents() { }

    public static boolean available(LivingEntity entity) {
        return !entity.level().isClientSide && !entity.isRemoved()
                && NativeEntityExtensions.eventsAvailable()
                && NativeEntityExtensions.state(entity).meldrite$isTracked()
                && EntityPotionEffectEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    public static <T> T withCause(LivingEntity entity, Cause cause, Supplier<T> operation) {
        CauseScope previous = CAUSES.get();
        CAUSES.set(new CauseScope(entity, cause, previous));
        try {
            return operation.get();
        } finally {
            if (previous == null) CAUSES.remove();
            else CAUSES.set(previous);
        }
    }

    private static Cause cause(LivingEntity entity, Cause fallback) {
        for (CauseScope scope = CAUSES.get(); scope != null; scope = scope.previous()) {
            if (scope.entity() == entity) return scope.cause();
        }
        return fallback;
    }

    private static Cause sourceCause(Entity source) {
        if (source instanceof ThrownPotion) return Cause.POTION_SPLASH;
        if (source instanceof AbstractArrow) return Cause.ARROW;
        if (source instanceof AreaEffectCloud) return Cause.AREA_EFFECT_CLOUD;
        return Cause.UNKNOWN;
    }

    public static boolean adding(LivingEntity entity, MobEffectInstance incoming, Entity source) {
        if (!available(entity)) return true;
        if (entity.getEffect(incoming.getEffect()) != null) return false;
        return decide(entity, null, incoming, Action.ADDED, sourceCause(source), false).allowed();
    }

    public static boolean forcing(LivingEntity entity, MobEffectInstance incoming, Entity source) {
        if (!available(entity)) return true;
        MobEffectInstance current = entity.getEffect(incoming.getEffect());
        Decision result = decide(entity, current, incoming,
                current == null ? Action.ADDED : Action.CHANGED, sourceCause(source), true);
        return result.allowed() && (current == null || result.override());
    }

    public static boolean update(LivingEntity entity, MobEffectInstance current,
                                 MobEffectInstance incoming, Entity source, Operation<Boolean> original) {
        if (!available(entity)) return original.call(current, incoming);
        boolean override = new MobEffectInstance(current).update(incoming);
        Decision result = decide(entity, current, incoming, Action.CHANGED, sourceCause(source), override);
        if (!result.allowed() || !result.override()) return false;
        // Paper's override flag controls both the native merge and its update notification.
        original.call(current, incoming);
        return true;
    }

    public static boolean removing(LivingEntity entity, MobEffectInstance current,
                                    Action action, Cause fallback) {
        return !available(entity) || decide(entity, current, null, action, fallback, false).allowed();
    }

    private static Decision decide(LivingEntity entity, MobEffectInstance current,
                                    MobEffectInstance incoming, Action action, Cause fallback,
                                    boolean override) {
        NativeEntityExtensions.requireThread(entity);
        MobEffect type = incoming == null ? current.getEffect() : incoming.getEffect();
        if (entity.getEffect(type) != current) return new Decision(false, override);
        Map<LivingEntity, Set<MobEffect>> callbacks = CALLBACKS.get();
        if (callbacks == null) {
            callbacks = new IdentityHashMap<>();
            CALLBACKS.set(callbacks);
        }
        Set<MobEffect> active = callbacks.computeIfAbsent(entity,
                ignored -> Collections.newSetFromMap(new IdentityHashMap<>()));
        // A plugin may change this effect during its callback. The outer operation rechecks it.
        if (!active.add(type)) return new Decision(true, override);
        try {
            var world = entity.level();
            CompoundTag before = save(current);
            CompoundTag proposed = save(incoming);
            var event = new EntityPotionEffectEvent(
                    (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(entity),
                    current == null ? null : CraftPotionUtil.toBukkit(current),
                    incoming == null ? null : CraftPotionUtil.toBukkit(incoming),
                    cause(entity, fallback), action, override);
            Bukkit.getPluginManager().callEvent(event);
            boolean valid = !event.isCancelled() && !entity.isRemoved() && entity.level() == world
                    && entity.getEffect(type) == current && java.util.Objects.equals(before, save(current))
                    && java.util.Objects.equals(proposed, save(incoming));
            return new Decision(valid, event.isOverride());
        } finally {
            active.remove(type);
            if (active.isEmpty()) callbacks.remove(entity);
            if (callbacks.isEmpty()) CALLBACKS.remove();
        }
    }

    private static CompoundTag save(MobEffectInstance effect) {
        return effect == null ? null : effect.save(new CompoundTag());
    }

    /** Plugin callbacks may edit the map without invalidating the native loop's cursor. */
    public static Iterator<MobEffect> keys(Map<MobEffect, MobEffectInstance> effects) {
        return new EffectIterator<>(effects, true);
    }

    public static Iterator<MobEffectInstance> values(Map<MobEffect, MobEffectInstance> effects) {
        return new EffectIterator<>(effects, false);
    }

    private static final class EffectIterator<T> implements Iterator<T> {
        private final Map<MobEffect, MobEffectInstance> effects;
        private final ArrayList<Entry> snapshot = new ArrayList<>();
        private final boolean keys;
        private int index;
        private Entry next;
        private Entry last;

        private EffectIterator(Map<MobEffect, MobEffectInstance> effects, boolean keys) {
            this.effects = effects;
            this.keys = keys;
            effects.forEach((type, effect) -> snapshot.add(new Entry(type, effect)));
        }

        @Override
        public boolean hasNext() {
            if (next != null && effects.get(next.type()) == next.effect()) return true;
            next = null;
            while (index < snapshot.size()) {
                Entry candidate = snapshot.get(index++);
                if (effects.get(candidate.type()) == candidate.effect()) {
                    next = candidate;
                    return true;
                }
            }
            return false;
        }

        @Override
        @SuppressWarnings("unchecked")
        public T next() {
            if (!hasNext()) throw new NoSuchElementException();
            last = next;
            next = null;
            return (T) (keys ? last.type() : last.effect());
        }

        @Override
        public void remove() {
            if (last == null) throw new IllegalStateException("EFFECT_ITERATOR_REMOVE_WITHOUT_NEXT");
            effects.remove(last.type(), last.effect());
            last = null;
        }
    }
}
