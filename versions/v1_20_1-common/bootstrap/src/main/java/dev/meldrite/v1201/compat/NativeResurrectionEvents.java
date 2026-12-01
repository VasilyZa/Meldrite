package dev.meldrite.v1201.compat;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Defers the native totem consumption until the resurrection callback has accepted it. */
public final class NativeResurrectionEvents {
    private static final ThreadLocal<Attempt> ATTEMPTS = new ThreadLocal<>();
    private static final ThreadLocal<HurtCall> HURT_CALLS = new ThreadLocal<>();

    private NativeResurrectionEvents() { }

    public record Result(boolean protectedByTotem, boolean interrupted) { }

    public static Result fromHurt(LivingEntity entity, DamageSource source, Operation<Boolean> original) {
        HurtCall previous = HURT_CALLS.get();
        HurtCall call = new HurtCall(entity, previous);
        HURT_CALLS.set(call);
        try {
            return new Result(original.call(entity, source), call.interrupted);
        } finally {
            if (previous == null) HURT_CALLS.remove();
            else HURT_CALLS.set(previous);
        }
    }

    public static boolean check(LivingEntity entity, DamageSource source, Operation<Boolean> original) {
        if (active(entity)) return false;
        if (!(entity.level() instanceof ServerLevel world) || entity.isRemoved()
                || !NativeEntityExtensions.eventsAvailable()) return original.call(source);
        if (NativeLimitedRegionEntities.owner(entity) != null) {
            throw new IllegalStateException("GENERATION_ENTITY_RESURRECTION_UNSUPPORTED");
        }
        NativeEntityExtensions.requireThread(world);
        Attempt previous = ATTEMPTS.get();
        Attempt attempt = new Attempt(entity, previous);
        ATTEMPTS.set(attempt);
        try {
            return original.call(source);
        } finally {
            if (previous == null) ATTEMPTS.remove();
            else ATTEMPTS.set(previous);
            // The outer hurt must not kill an entity healed, moved or removed by a callback.
            if (attempt.interrupted) {
                for (HurtCall call = HURT_CALLS.get(); call != null; call = call.previous) {
                    if (call.entity == entity) {
                        call.interrupted = true;
                        break;
                    }
                }
            }
        }
    }

    public static boolean active(LivingEntity entity) {
        return find(entity) != null;
    }

    public static void hand(LivingEntity entity, InteractionHand hand, ItemStack stack) {
        Attempt attempt = find(entity);
        if (attempt != null) {
            attempt.hand = hand;
            attempt.held = stack;
        }
    }

    /** Called around Forge's existing hook, once per hand considered by the native loop. */
    public static boolean nativeDecision(LivingEntity entity, Supplier<Boolean> original) {
        Attempt attempt = find(entity);
        if (attempt == null) return original.get();
        Hands before = new Hands(entity);
        boolean allowed = original.get();
        attempt.nativeVeto |= !allowed;
        boolean handsValid = before.matches(entity);
        boolean entityValid = valid(entity);
        if (!entityValid || !handsValid) attempt.invalid = true;
        return allowed && !attempt.invalid;
    }

    public static boolean invalid(LivingEntity entity) {
        Attempt attempt = find(entity);
        return attempt != null && attempt.invalid;
    }

    public static void consume(LivingEntity entity, ItemStack stack, int amount, Operation<Void> original) {
        Attempt attempt = find(entity);
        if (attempt == null) {
            original.call(stack, amount);
            return;
        }
        if (attempt.consumption != null || amount != 1 || attempt.hand == null || attempt.held != stack) {
            throw new IllegalStateException("RESURRECTION_CONSUMPTION_BOUNDARY_CHANGED");
        }
        if (!valid(entity) || entity.getItemInHand(attempt.hand) != stack || stack.isEmpty()) {
            attempt.invalid = true;
            return;
        }
        attempt.consumption = new Consumption(stack, amount, original, new Hands(entity));
    }

    /** Runs at the first load of the native selected-copy local, before its recovery branch. */
    public static ItemStack decide(LivingEntity entity, ItemStack selected) {
        Attempt attempt = find(entity);
        if (attempt == null) return selected;
        if (attempt.decided) throw new IllegalStateException("RESURRECTION_DECISION_REENTRY");
        attempt.decided = true;
        if (!valid(entity) || (selected == null && attempt.nativeVeto)) return null;
        boolean hasTotem = selected != null;
        if (hasTotem != (attempt.consumption != null)) {
            throw new IllegalStateException("RESURRECTION_SELECTION_BOUNDARY_CHANGED");
        }
        Hands before = hasTotem ? attempt.consumption.before : new Hands(entity);
        boolean handsValid = before.matches(entity);
        if (!valid(entity) || !handsValid) {
            attempt.invalid = true;
            return null;
        }
        EquipmentSlot hand = hasTotem
                ? (attempt.hand == InteractionHand.MAIN_HAND ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND)
                : null;
        var event = new EntityResurrectEvent(
                (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(entity), hand);
        event.setCancelled(!hasTotem);
        Bukkit.getPluginManager().callEvent(event);
        handsValid = before.matches(entity);
        boolean entityValid = valid(entity);
        if (!entityValid || !handsValid) {
            attempt.invalid = true;
            return null;
        }
        if (event.isCancelled()) return null;
        if (hasTotem) {
            Consumption consumption = attempt.consumption;
            consumption.original.call(consumption.stack, consumption.amount);
            attempt.consumed = true;
            if (!valid(entity)) return null;
        }
        // EMPTY is only a non-null local marker. Native recovery supplies every effect and signal.
        return hasTotem ? selected : ItemStack.EMPTY;
    }

    /** No-totem resurrection enters recovery without awarding totem statistics or criteria. */
    public static boolean statistic(LivingEntity entity, Runnable original) {
        Attempt attempt = find(entity);
        if (!valid(entity)) return false;
        if (attempt == null || attempt.consumed) original.run();
        return valid(entity);
    }

    public static boolean valid(LivingEntity entity) {
        Attempt attempt = find(entity);
        if (attempt == null) return true;
        if (!attempt.expected.matches(entity, true)) {
            attempt.invalid = true;
            attempt.interrupted = true;
        }
        return !attempt.invalid;
    }

    /** The native setHealth is the sole expected health mutation in the recovery tail. */
    public static boolean healthApplied(LivingEntity entity) {
        Attempt attempt = find(entity);
        if (attempt == null) return true;
        if (!attempt.expected.matches(entity, false)) {
            attempt.invalid = true;
            attempt.interrupted = true;
            return false;
        }
        attempt.expected = new EntityState(entity);
        return true;
    }

    private static Attempt find(LivingEntity entity) {
        for (Attempt attempt = ATTEMPTS.get(); attempt != null; attempt = attempt.previous) {
            if (attempt.entity == entity) return attempt;
        }
        return null;
    }

    private static NativeDeathAccess access(LivingEntity entity) {
        if (!(entity instanceof NativeDeathAccess access)) {
            throw new IllegalStateException("RESURRECTION_DEATH_ACCESS_MIXIN_MISSING");
        }
        return access;
    }

    private static final class Attempt {
        final LivingEntity entity;
        final Attempt previous;
        EntityState expected;
        InteractionHand hand;
        ItemStack held;
        Consumption consumption;
        boolean nativeVeto;
        boolean decided;
        boolean consumed;
        boolean invalid;
        boolean interrupted;

        Attempt(LivingEntity entity, Attempt previous) {
            this.entity = entity;
            this.previous = previous;
            this.expected = new EntityState(entity);
        }
    }

    private static final class HurtCall {
        final LivingEntity entity;
        final HurtCall previous;
        boolean interrupted;

        HurtCall(LivingEntity entity, HurtCall previous) {
            this.entity = entity;
            this.previous = previous;
        }
    }

    private record Consumption(ItemStack stack, int amount, Operation<Void> original, Hands before) { }

    private record Hands(HandState main, HandState off) {
        Hands(LivingEntity entity) {
            this(new HandState(entity.getItemInHand(InteractionHand.MAIN_HAND)),
                    new HandState(entity.getItemInHand(InteractionHand.OFF_HAND)));
        }

        boolean matches(LivingEntity entity) {
            return main.matches(entity.getItemInHand(InteractionHand.MAIN_HAND))
                    && off.matches(entity.getItemInHand(InteractionHand.OFF_HAND));
        }
    }

    private record HandState(ItemStack reference, Item item, int count, CompoundTag data) {
        HandState(ItemStack stack) {
            // Native save includes ForgeCaps. Never reconstruct or replace a capability provider.
            this(stack, NativeItemExtensions.item(stack), stack.getCount(), stack.save(new CompoundTag()).copy());
        }

        boolean matches(ItemStack stack) {
            return stack == reference && NativeItemExtensions.item(stack) == item && stack.getCount() == count
                    && data.equals(stack.save(new CompoundTag()));
        }
    }

    private static final class EntityState {
        final ServerLevel world;
        final UUID uuid;
        final Vec3 position;
        final int id;
        final float health;
        final float yaw;
        final float pitch;
        final boolean dead;
        final int deathTime;
        final boolean tracked;

        EntityState(LivingEntity entity) {
            this.world = (ServerLevel) entity.level();
            this.uuid = entity.getUUID();
            this.position = entity.position();
            this.id = entity.getId();
            this.health = entity.getHealth();
            this.yaw = entity.getYRot();
            this.pitch = entity.getXRot();
            this.dead = access(entity).meldrite$isDeathStarted();
            this.deathTime = entity.deathTime;
            this.tracked = NativeEntityExtensions.state(entity).meldrite$isTracked();
        }

        boolean matches(LivingEntity entity, boolean checkHealth) {
            return !entity.isRemoved() && entity.level() == world && uuid.equals(entity.getUUID())
                    && id == entity.getId() && position.equals(entity.position())
                    && Float.compare(yaw, entity.getYRot()) == 0 && Float.compare(pitch, entity.getXRot()) == 0
                    && (!checkHealth || Float.compare(health, entity.getHealth()) == 0)
                    && dead == access(entity).meldrite$isDeathStarted() && deathTime == entity.deathTime
                    && tracked == NativeEntityExtensions.state(entity).meldrite$isTracked();
        }
    }
}
