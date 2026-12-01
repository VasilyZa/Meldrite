package dev.meldrite.v1201.compat;

import dev.meldrite.v1201.hook.AnimalEntityPaperAccessMixin;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.entity.EntityAccess;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityEnterLoveModeEvent;

/** Gates the native breeding algorithm before it consumes the parents' state. */
public final class NativeAnimalBreeding {
    private record Food(Animal animal, Player player, ItemStack item, Food parent) {}
    private record Love(Animal animal, int ticks, Love parent) {}
    private static final ThreadLocal<Food> FEEDING = new ThreadLocal<>();
    private static final ThreadLocal<Love> LOVING = new ThreadLocal<>();
    private static final ThreadLocal<Breed> BREEDING = new ThreadLocal<>();

    private NativeAnimalBreeding() {}

    public static <T> T feeding(Animal animal, Player player, ItemStack food, Supplier<T> operation) {
        if (!(animal.level() instanceof ServerLevel)) return operation.get();
        NativeEntityExtensions.requireThread(animal);
        Food previous = FEEDING.get();
        FEEDING.set(new Food(animal, player, food.copy(), previous));
        try {
            return operation.get();
        } finally {
            restore(FEEDING, previous);
        }
    }

    public static void enterLove(Animal animal, Player player, Runnable operation) {
        if (!(animal.level() instanceof ServerLevel)) {
            operation.run();
            return;
        }
        NativeEntityExtensions.requireThread(animal);
        if (!NativeEntityExtensions.eventsAvailable()) {
            operation.run();
            return;
        }
        for (Love current = LOVING.get(); current != null; current = current.parent()) {
            if (current.animal() == animal) return;
        }
        Parent before = new Parent(animal);
        NativeAnimalState actor = player == null ? null : new NativeAnimalState(player);
        if (!before.valid() || player != null && player.level() != animal.level()) return;
        Love previous = LOVING.get();
        LOVING.set(new Love(animal, 600, previous));
        try {
            var event = new EntityEnterLoveModeEvent((org.bukkit.entity.Animals) NativeEntityExtensions.bukkit(animal),
                    player == null ? null : (org.bukkit.entity.HumanEntity) NativeEntityExtensions.bukkit(player), 600);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !before.valid() || actor != null && !actor.valid()) return;
            LOVING.set(new Love(animal, event.getTicksInLove(), previous));
            operation.run();
            ItemStack item = ItemStack.EMPTY;
            for (Food current = FEEDING.get(); current != null; current = current.parent()) {
                if (current.animal() == animal && current.player() == player) {
                    item = current.item().copy();
                    break;
                }
            }
            ((AnimalBreedingAccess) animal).meldrite$breedItem(animal.isInLove() ? item : ItemStack.EMPTY);
        } finally {
            restore(LOVING, previous);
        }
    }

    public static int loveTicks(Animal animal, int original) {
        Love love = LOVING.get();
        return love != null && love.animal() == animal ? love.ticks() : original;
    }

    public static void breed(Animal mother, Animal father, ServerLevel world, Runnable operation) {
        NativeEntityExtensions.requireThread(world);
        if (!NativeEntityExtensions.eventsAvailable()) {
            operation.run();
            return;
        }
        if (mother == father || mother.level() != world || father.level() != world
                || find(mother) != null || find(father) != null) return;
        Breed previous = BREEDING.get();
        Breed scope = new Breed(mother, father, world, previous);
        if (!scope.parentsValid()) return;
        BREEDING.set(scope);
        try {
            operation.run();
        } finally {
            try {
                scope.discardUnspawned();
            } finally {
                restore(BREEDING, previous);
            }
        }
    }

    public static void finish(Animal mother, Animal father, ServerLevel world, AgeableMob child, Runnable operation) {
        NativeEntityExtensions.requireThread(world);
        if (!NativeEntityExtensions.eventsAvailable()) {
            operation.run();
            return;
        }
        Breed scope = find(mother);
        // Egg-laying and pregnancy have no LivingEntity child. A callback cannot use
        // that entry point to commit parents already participating in a live birth.
        if (child == null) {
            if (scope == null && find(father) == null) operation.run();
            return;
        }
        if (scope == null) {
            breed(mother, father, world, () -> {
                find(mother).externalFinalization = true;
                finish(mother, father, world, child, operation);
            });
            return;
        }
        if (!approve(mother, father, world, child)) return;
        operation.run();
    }

    public static boolean canPrepare(Animal mother, Animal father, ServerLevel world, AgeableMob child) {
        if (!NativeEntityExtensions.eventsAvailable()) return true;
        Breed scope = find(mother);
        return scope != null && scope.mother.animal == mother && scope.father.animal == father
                && scope.world == world && scope.parentsValid() && child != mother && child != father
                && child.level() == world && !child.isRemoved() && child.isAlive()
                && !NativeEntityExtensions.state(child).meldrite$isTracked();
    }

    /** Called after the Loader has selected its final child and before parent mutations. */
    public static boolean approve(Animal mother, Animal father, ServerLevel world, AgeableMob child) {
        if (!NativeEntityExtensions.eventsAvailable()) return true;
        NativeEntityExtensions.requireThread(world);
        Breed scope = find(mother);
        if (scope == null || scope.mother.animal != mother || scope.father.animal != father || scope.world != world) {
            throw new IllegalStateException("ANIMAL_BREED_SCOPE_MISMATCH");
        }
        if (scope.decided || scope.child != null) return false;
        if (!canPrepare(mother, father, world, child)) return false;
        scope.child = child;
        scope.childState = new NativeAnimalState(child);
        ServerPlayer breeder = mother.getLoveCause();
        if (breeder == null) breeder = father.getLoveCause();
        NativeAnimalState breederState = breeder == null ? null : new NativeAnimalState(breeder);
        var item = ((AnimalBreedingAccess) mother).meldrite$breedItem();
        if (item.isEmpty()) item = ((AnimalBreedingAccess) father).meldrite$breedItem();
        var event = new EntityBreedEvent((org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(child),
                (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(mother),
                (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(father),
                breeder == null ? null : (org.bukkit.entity.LivingEntity) NativeEntityExtensions.bukkit(breeder),
                item.isEmpty() ? null : CraftItemStack.asBukkitCopy(item), mother.getRandom().nextInt(7) + 1);
        Bukkit.getPluginManager().callEvent(event);
        scope.decided = true;
        scope.allowed = !event.isCancelled() && scope.parentsValid() && scope.childState.valid()
                && !NativeEntityExtensions.state(child).meldrite$isTracked()
                && (breederState == null || breederState.valid());
        scope.experience = event.getExperience();
        if (scope.allowed) NativeEntitySpawnEvents.remember(child, MobSpawnType.BREEDING);
        return scope.allowed;
    }

    public static void addChild(Animal mother, Entity child, Runnable operation) {
        Breed scope = find(mother);
        if (scope == null) {
            operation.run();
            return;
        }
        if (scope.child != child || !scope.allowed || !scope.identitiesValid()) return;
        scope.inserting = true;
        try {
            operation.run();
        } finally {
            scope.inserting = false;
        }
        scope.inserted = NativeEntityExtensions.state(child).meldrite$isTracked()
                && child.level() == scope.world && !child.isRemoved();
        if (scope.inserted && scope.identitiesValid() && scope.experienceInsertion != null) {
            scope.experienceInsertion.getAsBoolean();
            scope.experienceInsertion = null;
        }
    }

    public static boolean childInitialized(Animal mother, Entity child) {
        Breed scope = find(mother);
        return scope != null && scope.child == child && scope.allowed;
    }

    /** Runs both before Loader admission and after the existing Bukkit spawn callback. */
    public static boolean allowInsertion(EntityAccess access) {
        for (Breed scope = BREEDING.get(); scope != null; scope = scope.parent) {
            if (scope.child == access) return scope.allowed && scope.inserting && scope.identitiesValid()
                    && !NativeEntityExtensions.state(scope.child).meldrite$isTracked();
        }
        return true;
    }

    public static int experienceRoll(Animal mother, IntSupplier original) {
        Breed scope = find(mother);
        // Native code adds one to this roll. Zero experience is suppressed at the insertion boundary.
        return scope != null && scope.allowed ? scope.experience - 1 : original.getAsInt();
    }

    public static boolean addExperience(Animal mother, Entity entity, BooleanSupplier operation) {
        Breed scope = find(mother);
        if (scope == null || !(entity instanceof ExperienceOrb)) return operation.getAsBoolean();
        if (!scope.allowed || scope.experience <= 0 || !scope.identitiesValid()) return false;
        if (scope.inserted || scope.externalFinalization) return operation.getAsBoolean();
        scope.experienceInsertion = operation;
        return false;
    }

    private static Breed find(Animal animal) {
        for (Breed current = BREEDING.get(); current != null; current = current.parent) {
            if (current.mother.animal == animal || current.father.animal == animal) return current;
        }
        return null;
    }

    private static <T> void restore(ThreadLocal<T> local, T previous) {
        if (previous == null) local.remove();
        else local.set(previous);
    }

    private static final class Parent {
        private final Animal animal;
        private final NativeAnimalState identity;
        private final int age;
        private final int love;
        private final UUID cause;
        private final long revision;

        private Parent(Animal animal) {
            this.animal = animal;
            this.identity = new NativeAnimalState(animal);
            this.age = animal.getAge();
            this.love = animal.getInLoveTime();
            this.cause = ((AnimalEntityPaperAccessMixin) animal).meldrite$getLoveCause();
            this.revision = ((AnimalBreedingAccess) animal).meldrite$loveRevision();
        }

        private boolean valid() {
            return identity.valid() && animal.getAge() == age && animal.getInLoveTime() == love
                    && Objects.equals(cause, ((AnimalEntityPaperAccessMixin) animal).meldrite$getLoveCause())
                    && revision == ((AnimalBreedingAccess) animal).meldrite$loveRevision();
        }
    }

    private static final class Breed {
        private final Parent mother;
        private final Parent father;
        private final ServerLevel world;
        private final Breed parent;
        private AgeableMob child;
        private NativeAnimalState childState;
        private boolean decided;
        private boolean allowed;
        private boolean inserting;
        private boolean inserted;
        private boolean externalFinalization;
        private int experience;
        private BooleanSupplier experienceInsertion;

        private Breed(Animal mother, Animal father, ServerLevel world, Breed parent) {
            this.mother = new Parent(mother);
            this.father = new Parent(father);
            this.world = world;
            this.parent = parent;
        }

        private boolean parentsValid() {
            return mother.valid() && father.valid();
        }

        private boolean identitiesValid() {
            return mother.identity.valid() && father.identity.valid() && childState != null && childState.valid();
        }

        private void discardUnspawned() {
            if (externalFinalization || child == null || NativeEntityExtensions.state(child).meldrite$isTracked()) return;
            for (Entity member : child.getSelfAndPassengers().toList()) {
                if (member != mother.animal && member != father.animal && !member.isRemoved()
                        && !NativeEntityExtensions.state(member).meldrite$isTracked()) member.discard();
            }
        }
    }
}
