package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.CraftEquipmentSlot;
import org.bukkit.entity.FishHook;
import org.bukkit.event.player.PlayerFishEvent;

/** Coordinates fishing callbacks around the native rod, loot and retrieval algorithms. */
public final class NativeFishingEvents {
    private static final ThreadLocal<RodUse> USES = new ThreadLocal<>();
    private static final ThreadLocal<Action> ACTIONS = new ThreadLocal<>();

    private NativeFishingEvents() { }

    /** A started submission cannot be replayed after a native admission callback fails. */
    public interface HookAccess {
        boolean meldrite$fishingSubmitted();
        void meldrite$fishingSubmitted(boolean submitted);
    }

    public static InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand,
            Supplier<InteractionResultHolder<ItemStack>> original) {
        if (!(level instanceof ServerLevel world)) return original.get();
        NativeEntityExtensions.requireThread(world);
        if (!NativeEntityExtensions.eventsAvailable()) return original.get();
        if (findUse(player, player.fishing) != null || busy(player, player.fishing)) {
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        }
        RodUse scope = new RodUse(world, player, hand, USES.get());
        USES.set(scope);
        try {
            // Forge stack copies may invoke Capability callbacks. The use must already be locked.
            scope.snapshot = scope.rod.copy();
            if (!scope.heldValid() || player.fishing != scope.previousHook) throw new Halt(scope);
            return original.get();
        } catch (Halt halt) {
            if (halt.scope != scope) throw halt;
            return InteractionResultHolder.pass(player.getItemInHand(hand));
        } finally {
            try {
                if (scope.created != null && !scope.admitted
                        && !NativeEntityExtensions.state(scope.created).meldrite$isTracked()) {
                    if (!scope.created.isRemoved() && scope.created.level() == world
                            && scope.created.getPlayerOwner() == player) scope.created.discard();
                    if (player.fishing == scope.created) player.fishing = null;
                }
            } finally {
                restore(USES, scope.parent);
            }
        }
    }

    public static void rodSound(Player player, Runnable original) {
        RodUse scope = findUse(player);
        if (scope != null && scope.previousHook == null && !scope.admitted) scope.castSound = original;
        else original.run();
    }

    public static boolean cast(Player player, Level level, Entity entity, BooleanSupplier original) {
        if (!(entity instanceof FishingHook hook)) return original.getAsBoolean();
        RodUse scope = findUse(player);
        if (scope == null) return original.getAsBoolean();
        scope.created = hook;
        if (scope.previousHook != null || level != scope.world || !scope.valid(hook)) throw new Halt(scope);
        CallbackState before = new CallbackState(hook, scope.player, scope.rod);
        if (!before.valid() || !scope.valid(hook)) throw new Halt(scope);
        var event = event(scope.player, hook, null, PlayerFishEvent.State.FISHING, scope.hand);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !before.valid() || !scope.valid(hook)
                || NativeEntityExtensions.state(hook).meldrite$isTracked()) throw new Halt(scope);
        if (scope.castSound != null) scope.castSound.run();
        if (!before.valid() || !scope.valid(hook)) throw new Halt(scope);
        scope.admitted = original.getAsBoolean();
        if (!scope.admitted || !before.valid() || !scope.valid(hook)) throw new Halt(scope);
        return true;
    }

    public static int retrieveFromRod(Player player, FishingHook hook, ItemStack rod, IntSupplier original) {
        RodUse scope = findUse(player);
        if (scope == null) return original.getAsInt();
        if (scope.previousHook != hook || scope.rod != rod || !scope.valid(hook)) throw new Halt(scope);
        scope.invokingRetrieve = true;
        int damage;
        try {
            damage = original.getAsInt();
        } finally {
            scope.invokingRetrieve = false;
        }
        if (scope.interrupted || !scope.heldValid()
                || hook.level() != scope.world || hook.getPlayerOwner() != player
                || (scope.player.fishing != hook && scope.player.fishing != null)) throw new Halt(scope);
        return damage;
    }

    public static void tick(FishingHook hook, Runnable original) {
        if (!(hook.level() instanceof ServerLevel world)) {
            original.run();
            return;
        }
        NativeEntityExtensions.requireThread(world);
        Player player = hook.getPlayerOwner();
        if (!NativeEntityExtensions.eventsAvailable() || !(player instanceof ServerPlayer)) {
            original.run();
            return;
        }
        if (busy(player, hook) || findUse(player, hook) != null) return;
        Action scope = new Action(hook, player, world, ACTIONS.get());
        ACTIONS.set(scope);
        try {
            original.run();
        } catch (Halt halt) {
            if (halt.scope != scope) throw halt;
        } finally {
            restore(ACTIONS, scope.parent);
        }
    }

    public static boolean bite(FishingHook hook) {
        Action scope = find(hook);
        return scope == null || !scope.dispatch(null, PlayerFishEvent.State.BITE, 0).isCancelled();
    }

    public static void failedAttempt(FishingHook hook) {
        Action scope = find(hook);
        // FAILED_ATTEMPT reports an expired native nibble. Its cancellation flag has no native action to veto.
        if (scope != null) scope.dispatch(null, PlayerFishEvent.State.FAILED_ATTEMPT, 0);
    }

    public static int retrieve(FishingHook hook, ItemStack rod, IntSupplier original) {
        if (!(hook.level() instanceof ServerLevel world)) return original.getAsInt();
        NativeEntityExtensions.requireThread(world);
        Player player = hook.getPlayerOwner();
        if (!NativeEntityExtensions.eventsAvailable() || !(player instanceof ServerPlayer)) return original.getAsInt();
        RodUse use = findUse(player, hook);
        if (busy(player, hook) || ((HookAccess) hook).meldrite$fishingSubmitted()
                || use != null && (use.player != player || !use.invokingRetrieve
                        || use.previousHook != hook || use.rod != rod)) return 0;
        Retrieval scope = new Retrieval(hook, player, world, ACTIONS.get());
        ACTIONS.set(scope);
        try {
            scope.before = new CallbackState(hook, player, rod);
            scope.validate();
            // shouldStopFishing, native loot selection, Loader hooks and rodDamage run exactly once here.
            return original.getAsInt();
        } catch (Halt halt) {
            if (halt.scope != scope) throw halt;
            if (use != null) use.interrupted = true;
            return 0;
        } finally {
            restore(ACTIONS, scope.parent);
        }
    }

    public static void validateLoot(FishingHook hook) {
        Retrieval scope = retrieval(hook);
        if (scope != null) scope.validate();
    }

    /** Called after the real Forge bus post, before either of its native branches. */
    public static void loaderDecision(FishingHook hook, boolean cancelled) {
        Retrieval scope = retrieval(hook);
        if (scope == null) return;
        scope.validate();
        scope.loaderCancelled = cancelled;
    }

    public static void pullCaught(FishingHook hook, Entity caught, Runnable original) {
        Retrieval scope = retrieval(hook);
        if (scope == null) {
            original.run();
            return;
        }
        if (caught != scope.before.hooked || caught.isRemoved() || caught.level() != scope.world) throw new Halt(scope);
        if (scope.dispatch(caught, PlayerFishEvent.State.CAUGHT_ENTITY, 0).isCancelled()) throw new Halt(scope);
        scope.pending.add(original);
    }

    public static void defer(FishingHook hook, Runnable original) {
        Retrieval scope = retrieval(hook);
        if (scope == null) original.run();
        else {
            scope.validate();
            scope.pending.add(original);
        }
    }

    public static boolean add(FishingHook hook, Level level, Entity entity, BooleanSupplier original) {
        Retrieval scope = retrieval(hook);
        if (scope == null) return original.getAsBoolean();
        scope.validate();
        if (!unsubmitted(entity, scope.world) || level != scope.world) throw new Halt(scope);
        if (entity instanceof ItemEntity item) {
            PendingCatch caught = new PendingCatch(item);
            scope.catches.add(caught);
            scope.currentCatch = caught;
            scope.pending.add(() -> {
                caught.submitted = true;
                original.getAsBoolean();
            });
        } else if (entity instanceof ExperienceOrb) {
            if (scope.currentCatch == null || !scope.currentCatch.decided) {
                throw new IllegalStateException("FISHING_EXPERIENCE_WITHOUT_CATCH");
            }
            if (scope.currentCatch.experience > 0) scope.pending.add(() -> {
                if (!unsubmitted(entity, scope.world)) throw new Halt(scope);
                original.getAsBoolean();
            });
        } else {
            throw new IllegalStateException("FISHING_UNEXPECTED_RETRIEVE_ENTITY");
        }
        // Both native insertion results are discarded by retrieve. Admission occurs after all Bukkit decisions.
        return false;
    }

    public static int experience(FishingHook hook, IntSupplier originalRoll) {
        Retrieval scope = retrieval(hook);
        if (scope == null) return originalRoll.getAsInt();
        scope.validate();
        PendingCatch caught = scope.currentCatch;
        if (caught == null || caught.decided) throw new IllegalStateException("FISHING_EXPERIENCE_SCOPE_MISMATCH");
        int experience = originalRoll.getAsInt() + 1;
        var event = scope.dispatch(caught.item, PlayerFishEvent.State.CAUGHT_FISH, experience);
        if (event.isCancelled()) throw new Halt(scope);
        caught.experience = Math.max(0, event.getExpToDrop());
        caught.decided = true;
        // The native expression adds one, and its native ExperienceOrb is admitted only for positive XP.
        return caught.experience - 1;
    }

    public static void finish(FishingHook hook, int nativeDamage, Runnable originalDiscard) {
        Retrieval scope = retrieval(hook);
        if (scope == null) {
            originalDiscard.run();
            return;
        }
        scope.validate();
        if (!scope.loaderCancelled) {
            if (hook.onGround()) {
                if (scope.dispatch(null, PlayerFishEvent.State.IN_GROUND, 0).isCancelled()) throw new Halt(scope);
            } else if (nativeDamage == 0) {
                if (scope.dispatch(null, PlayerFishEvent.State.REEL_IN, 0).isCancelled()) throw new Halt(scope);
            }
        }
        scope.validate();
        ((HookAccess) hook).meldrite$fishingSubmitted(true);
        try {
            for (Runnable submission : scope.pending) {
                scope.validate();
                submission.run();
            }
            scope.validate();
        } catch (RuntimeException | Error failure) {
            try {
                scope.discardOwned(originalDiscard);
            } catch (RuntimeException | Error cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
        scope.discardOwned(originalDiscard);
    }

    /** Native remove must not erase a hook selected by a callback for this player. */
    public static boolean mayClearOwner(FishingHook hook) {
        Player owner = hook.getPlayerOwner();
        return !(hook.level() instanceof ServerLevel) || owner == null || owner.fishing == hook;
    }

    private static PlayerFishEvent event(Player player, FishingHook hook, Entity caught,
            PlayerFishEvent.State state, InteractionHand hand) {
        return new PlayerFishEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                caught == null ? null : NativeEntityExtensions.bukkit(caught),
                (FishHook) NativeEntityExtensions.bukkit(hook),
                hand == null ? null : CraftEquipmentSlot.getHand(hand), state);
    }

    private static boolean unsubmitted(Entity entity, ServerLevel world) {
        return entity.level() == world && !entity.isRemoved() && world.hasChunkAt(entity.blockPosition())
                && !NativeEntityExtensions.state(entity).meldrite$isTracked();
    }

    private static RodUse findUse(Player player) {
        return findUse(player, null);
    }

    private static RodUse findUse(Player player, FishingHook hook) {
        for (RodUse scope = USES.get(); scope != null; scope = scope.parent) {
            if (scope.player == player || hook != null && (scope.previousHook == hook || scope.created == hook)) return scope;
        }
        return null;
    }

    private static Action find(FishingHook hook) {
        for (Action scope = ACTIONS.get(); scope != null; scope = scope.parent) {
            if (scope.hook == hook) return scope;
        }
        return null;
    }

    private static Retrieval retrieval(FishingHook hook) {
        Action scope = find(hook);
        return scope instanceof Retrieval retrieval ? retrieval : null;
    }

    private static boolean busy(Player player, FishingHook hook) {
        for (Action scope = ACTIONS.get(); scope != null; scope = scope.parent) {
            if (scope.player == player || scope.hook == hook) return true;
        }
        return false;
    }

    private static <T> void restore(ThreadLocal<T> local, T previous) {
        if (previous == null) local.remove(); else local.set(previous);
    }

    private static class Action {
        final FishingHook hook;
        final Player player;
        final ServerLevel world;
        final Action parent;

        Action(FishingHook hook, Player player, ServerLevel world, Action parent) {
            this.hook = hook;
            this.player = player;
            this.world = world;
            this.parent = parent;
        }

        void validate() {
            NativeEntityExtensions.requireThread(world);
            if (hook.level() != world || player.level() != world || hook.isRemoved() || !player.isAlive()
                    || hook.getPlayerOwner() != player || player.fishing != hook
                    || !world.hasChunkAt(hook.blockPosition()) || !world.hasChunkAt(player.blockPosition())) {
                throw new Halt(this);
            }
        }

        PlayerFishEvent dispatch(Entity caught, PlayerFishEvent.State state, int experience) {
            validate();
            CallbackState before = new CallbackState(hook, player, null);
            Level caughtWorld = caught == null ? null : caught.level();
            Vec3 caughtPosition = caught == null ? null : caught.position();
            validate();
            if (!before.valid()) throw new Halt(this);
            var event = event(player, hook, caught, state, null);
            event.setExpToDrop(experience);
            Bukkit.getPluginManager().callEvent(event);
            validate();
            if (!before.valid() || caught != null && (caught.level() != caughtWorld || caught.isRemoved()
                    || caught.level() != world || !world.hasChunkAt(caught.blockPosition())
                    || state == PlayerFishEvent.State.CAUGHT_ENTITY && !caught.position().equals(caughtPosition))) {
                throw new Halt(this);
            }
            return event;
        }
    }

    private static final class Retrieval extends Action {
        CallbackState before;
        final List<Runnable> pending = new ArrayList<>();
        final List<PendingCatch> catches = new ArrayList<>();
        PendingCatch currentCatch;
        boolean loaderCancelled;

        Retrieval(FishingHook hook, Player player, ServerLevel world, Action parent) {
            super(hook, player, world, parent);
        }

        @Override
        void validate() {
            super.validate();
            if (before == null || !before.valid()) throw new Halt(this);
            for (PendingCatch caught : catches) {
                if (!caught.submitted && !unsubmitted(caught.item, world)) throw new Halt(this);
            }
        }

        void discardOwned(Runnable original) {
            if (!hook.isRemoved() && hook.level() == world && hook.getPlayerOwner() == player
                    && player.fishing == hook) original.run();
        }
    }

    private static final class PendingCatch {
        final ItemEntity item;
        int experience;
        boolean decided;
        boolean submitted;

        PendingCatch(ItemEntity item) { this.item = item; }
    }

    private static final class RodUse {
        final ServerLevel world;
        final Player player;
        final InteractionHand hand;
        final ItemStack rod;
        ItemStack snapshot;
        final FishingHook previousHook;
        final RodUse parent;
        final Vec3 playerPosition;
        FishingHook created;
        Runnable castSound;
        boolean admitted;
        boolean invokingRetrieve;
        boolean interrupted;

        RodUse(ServerLevel world, Player player, InteractionHand hand, RodUse parent) {
            this.world = world;
            this.player = player;
            this.hand = hand;
            this.rod = player.getItemInHand(hand);
            this.previousHook = player.fishing;
            this.parent = parent;
            this.playerPosition = player.position();
        }

        boolean heldValid() {
            return snapshot != null && ItemStack.matches(rod, snapshot)
                    && player.level() == world && player.isAlive() && world.hasChunkAt(player.blockPosition())
                    && player.position().equals(playerPosition) && player.getItemInHand(hand) == rod;
        }

        boolean valid(FishingHook hook) {
            return heldValid() && hook.level() == world && !hook.isRemoved()
                    && world.hasChunkAt(hook.blockPosition())
                    && hook.getPlayerOwner() == player && player.fishing == hook;
        }
    }

    private static final class CallbackState {
        final FishingHook hook;
        final Player player;
        final Level world;
        final Entity hooked;
        final Vec3 hookedPosition;
        final Vec3 hookPosition;
        final Vec3 playerPosition;
        final boolean grounded;
        final ItemStack mainHand;
        final ItemStack offHand;
        final ItemStack mainSnapshot;
        final ItemStack offSnapshot;
        final ItemStack rod;
        final ItemStack rodSnapshot;

        CallbackState(FishingHook hook, Player player, ItemStack rod) {
            this.hook = hook;
            this.player = player;
            this.world = hook.level();
            this.hooked = ((FishingBobberNativeAccess) hook).meldrite$getHookedEntity();
            this.hookedPosition = hooked == null ? null : hooked.position();
            this.hookPosition = hook.position();
            this.playerPosition = player.position();
            this.grounded = hook.onGround();
            this.mainHand = player.getItemInHand(InteractionHand.MAIN_HAND);
            this.offHand = player.getItemInHand(InteractionHand.OFF_HAND);
            this.mainSnapshot = mainHand.copy();
            this.offSnapshot = offHand.copy();
            this.rod = rod;
            this.rodSnapshot = rod == null ? null : rod.copy();
        }

        boolean valid() {
            // Capability compatibility checks may call Mod code. Recheck native identities afterwards.
            return ItemStack.matches(mainHand, mainSnapshot) && ItemStack.matches(offHand, offSnapshot)
                    && (rod == null || ItemStack.matches(rod, rodSnapshot))
                    && hook.level() == world && player.level() == world && !hook.isRemoved() && player.isAlive()
                    && world.hasChunkAt(hook.blockPosition()) && world.hasChunkAt(player.blockPosition())
                    && hook.getPlayerOwner() == player && player.fishing == hook && hook.onGround() == grounded
                    && hook.position().equals(hookPosition) && player.position().equals(playerPosition)
                    && ((FishingBobberNativeAccess) hook).meldrite$getHookedEntity() == hooked
                    && (hooked == null || !hooked.isRemoved() && hooked.level() == world
                            && hooked.position().equals(hookedPosition) && world.hasChunkAt(hooked.blockPosition()))
                    && player.getItemInHand(InteractionHand.MAIN_HAND) == mainHand
                    && player.getItemInHand(InteractionHand.OFF_HAND) == offHand;
        }
    }

    /** A private control transfer caught only by its own native invocation wrapper. */
    private static final class Halt extends RuntimeException {
        final Object scope;

        Halt(Object scope) {
            super(null, null, false, false);
            this.scope = scope;
        }
    }
}
