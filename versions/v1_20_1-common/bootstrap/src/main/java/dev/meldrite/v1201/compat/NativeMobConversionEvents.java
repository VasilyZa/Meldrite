package dev.meldrite.v1201.compat;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityTransformEvent;

public final class NativeMobConversionEvents {
    private record Context(Mob original, EntityTransformEvent.TransformReason transform, CreatureSpawnEvent.SpawnReason spawn) {}

    private static final ThreadLocal<Context> ACTIVE = new ThreadLocal<>();
    private static final ThreadLocal<Conversion> CONVERSION = new ThreadLocal<>();

    private NativeMobConversionEvents() {}

    public static <T extends Mob> T convert(Mob original, EntityType<T> type, boolean equipment, EntityTransformEvent.TransformReason transform, CreatureSpawnEvent.SpawnReason spawn) {
        NativeEntityExtensions.requireThread(original);
        var previous = ACTIVE.get();
        ACTIVE.set(new Context(original, transform, spawn));
        try {
            return original.convertTo(type, equipment);
        } finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static <T extends Mob> T withConversion(Mob original, Supplier<T> operation) {
        NativeEntityExtensions.requireThread(original);
        Conversion previous = CONVERSION.get();
        for (Conversion active = previous; active != null; active = active.parent) {
            if (active.original == original) return null;
        }
        Conversion conversion = new Conversion(original, previous);
        CONVERSION.set(conversion);
        boolean completed = false;
        Throwable failure = null;
        try (var removal = NativeEntityTeleport.beginRemoval(original)) {
            T result = operation.get();
            completed = result != null;
            return result;
        } catch (RuntimeException | Error caught) {
            failure = caught;
            throw caught;
        } finally {
            try {
                if (!completed && !conversion.sourceRemovalCommitted()) conversion.rollback(failure);
            } finally {
                if (previous == null) CONVERSION.remove();
                else CONVERSION.set(previous);
            }
        }
    }

    public static ItemStack copyEquipment(Mob original, ItemStack stack) {
        Conversion conversion = current(original);
        // A Mod may share one ItemStack between slots. Vanilla copyAndClear transfers that object once.
        if (conversion.equipment.containsKey(stack)) return ItemStack.EMPTY;
        ItemStack copy = stack.copy();
        conversion.equipment.put(stack, stack.getCount());
        return copy;
    }

    public static void setConverted(Mob original, Mob converted) {
        current(original).converted = converted;
    }

    public static boolean addConverted(Mob original, Mob converted, BooleanSupplier insertion) {
        Conversion conversion = current(original);
        conversion.converted = converted;
        Context context = ACTIVE.get();
        boolean explicit = context != null && context.original() == original;
        conversion.added = allow(original, converted) && !original.isRemoved() && !converted.isRemoved()
                && (explicit ? NativeEntitySpawnEvents.withoutEvent(converted, insertion) : insertion.getAsBoolean())
                && !original.isRemoved() && !converted.isRemoved();
        return conversion.added;
    }

    public static boolean completeInsertion(Mob original) {
        Conversion conversion = current(original);
        if (!conversion.added || original.isRemoved() || conversion.converted.isRemoved()) return false;
        conversion.equipment.replaceAll((stack, count) -> stack.getCount());
        conversion.cleared = true;
        conversion.equipment.keySet().forEach(stack -> stack.setCount(0));
        return true;
    }

    public static boolean allow(Mob original, Mob converted) {
        var context = ACTIVE.get();
        if (context == null || context.original() != original || !NativeEntityExtensions.eventsAvailable()) return true;
        var api = NativeEntityExtensions.bukkit(converted);
        var transform = new EntityTransformEvent(NativeEntityExtensions.bukkit(original), List.of(api), context.transform());
        Bukkit.getPluginManager().callEvent(transform);
        if (transform.isCancelled()) return false;
        return NativeEntitySpawnEvents.dispatch(converted, api, context.spawn(), Bukkit.getPluginManager());
    }

    private static Conversion current(Mob original) {
        Conversion conversion = CONVERSION.get();
        if (conversion == null || conversion.original != original) {
            throw new IllegalStateException("MOB_CONVERSION_SCOPE_MISSING");
        }
        return conversion;
    }

    private static final class Conversion {
        final Mob original;
        final Conversion parent;
        final Map<ItemStack, Integer> equipment = new IdentityHashMap<>();
        Mob converted;
        boolean added;
        boolean cleared;

        Conversion(Mob original, Conversion parent) {
            this.original = original;
            this.parent = parent;
        }

        boolean sourceRemovalCommitted() {
            // Once native removal committed, the inserted replacement owns the equipment.
            return added && cleared && original.isRemoved() && converted != null && !converted.isRemoved();
        }

        void rollback(Throwable failure) {
            Throwable cleanupFailure = null;
            try {
                if (cleared) equipment.forEach(ItemStack::setCount);
            } catch (RuntimeException | Error cleanup) {
                cleanupFailure = cleanup;
            }
            try {
                if (converted != null && converted != original) {
                    try (var removal = NativeEntityTeleport.beginRemoval(converted)) {
                        converted.discard();
                    }
                }
            } catch (RuntimeException | Error cleanup) {
                if (cleanupFailure == null) cleanupFailure = cleanup;
                else if (cleanupFailure != cleanup) cleanupFailure.addSuppressed(cleanup);
            }
            if (cleanupFailure == null) return;
            if (failure != null) {
                if (cleanupFailure != failure) failure.addSuppressed(cleanupFailure);
            } else if (cleanupFailure instanceof RuntimeException exception) throw exception;
            else if (cleanupFailure instanceof Error error) throw error;
        }
    }
}
