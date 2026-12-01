package dev.meldrite.v1201.compat;

import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import org.bukkit.Bukkit;
import org.bukkit.event.entity.EntityTameEvent;

/** One decision shared by the natural success branch and its native tame commit. */
public final class NativeAnimalTaming {
    private static final ThreadLocal<Attempt> ATTEMPTS = new ThreadLocal<>();

    private NativeAnimalTaming() {}

    public static <T> T attempt(Animal animal, boolean ridden, Supplier<T> operation, T rejected) {
        if (!(animal.level() instanceof ServerLevel)) return operation.get();
        NativeEntityExtensions.requireThread(animal);
        if (!NativeEntityExtensions.eventsAvailable()) return operation.get();
        if (find(animal) != null) return rejected;
        Attempt previous = ATTEMPTS.get();
        Attempt scope = new Attempt(animal, ridden, previous);
        if (!scope.identity.valid()) return rejected;
        ATTEMPTS.set(scope);
        try {
            return operation.get();
        } finally {
            if (previous == null) ATTEMPTS.remove();
            else ATTEMPTS.set(previous);
        }
    }

    /** Loader-specific callers reach this only after their own successful tame decision. */
    public static boolean allow(Animal animal, Player player) {
        if (!(animal.level() instanceof ServerLevel)) return true;
        NativeEntityExtensions.requireThread(animal);
        if (!NativeEntityExtensions.eventsAvailable()) return true;
        Attempt scope = find(animal);
        if (scope == null) throw new IllegalStateException("ANIMAL_TAME_SCOPE_MISSING");
        if (scope.deciding || scope.consumed) return false;
        if (scope.decided) return scope.player == player && scope.allowed && scope.valid();
        scope.decided = true;
        scope.player = player;
        scope.playerState = new NativeAnimalState(player);
        if (!scope.valid()) return false;
        scope.deciding = true;
        try {
            var event = new EntityTameEvent((org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(animal),
                    (org.bukkit.entity.AnimalTamer) NativeEntityExtensions.bukkit(player));
            Bukkit.getPluginManager().callEvent(event);
            scope.allowed = !event.isCancelled() && scope.valid();
            return scope.allowed;
        } finally {
            scope.deciding = false;
        }
    }

    public static <T> T tame(Animal animal, Player player, Supplier<T> operation, T rejected) {
        if (!(animal.level() instanceof ServerLevel)) return operation.get();
        NativeEntityExtensions.requireThread(animal);
        if (!NativeEntityExtensions.eventsAvailable()) return operation.get();
        if (find(animal) == null) {
            return attempt(animal, false, () -> {
                find(animal).direct = true;
                return tame(animal, player, operation, rejected);
            }, rejected);
        }
        // A Loader callback cannot commit a natural attempt before its veto is known.
        Attempt scope = find(animal);
        if (!scope.direct && !scope.decided) return rejected;
        if (!allow(animal, player)) return rejected;
        scope.consumed = true;
        return operation.get();
    }

    public static boolean interrupted(Animal animal, Player player) {
        Attempt scope = find(animal);
        return scope != null && (!scope.identity.valid() || player.isRemoved() || !player.isAlive()
                || player.level() != animal.level() || scope.playerState != null && !scope.playerState.valid()
                || scope.ridden && (animal.getFirstPassenger() != player || player.getVehicle() != animal));
    }

    private static Attempt find(Animal animal) {
        for (Attempt current = ATTEMPTS.get(); current != null; current = current.parent) {
            if (current.animal == animal) return current;
        }
        return null;
    }

    private static final class Attempt {
        private final Animal animal;
        private final NativeAnimalState identity;
        private final boolean ridden;
        private final Attempt parent;
        private Player player;
        private NativeAnimalState playerState;
        private boolean deciding;
        private boolean decided;
        private boolean allowed;
        private boolean consumed;
        private boolean direct;

        private Attempt(Animal animal, boolean ridden, Attempt parent) {
            this.animal = animal;
            this.identity = new NativeAnimalState(animal);
            this.ridden = ridden;
            this.parent = parent;
        }

        private boolean valid() {
            return identity.valid() && player != null && player.level() == animal.level() && playerState.valid()
                    && (!ridden || animal.getFirstPassenger() == player && player.getVehicle() == animal);
        }
    }
}
