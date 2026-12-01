package dev.meldrite.v1201.compat;

import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventory;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventoryDoubleChest;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Coordinates native transfers before extraction, including capability-backed inventories. */
public final class NativeInventoryTransfers {
    private static final ThreadLocal<Set<Object>> DISPATCHING = ThreadLocal.withInitial(
            () -> Collections.newSetFromMap(new IdentityHashMap<>()));
    private static final ThreadLocal<PushScope> PUSH = new ThreadLocal<>();

    private NativeInventoryTransfers() { }

    public static boolean moveEvents() {
        return NativeEntityExtensions.eventsAvailable()
                && InventoryMoveItemEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    public static Inventory inventory(Container container) {
        if (container instanceof CompoundContainer combined) return new CraftInventoryDoubleChest(combined);
        InventoryHolder holder = null;
        if (container instanceof Entity entity) {
            var facade = NativeEntityExtensions.bukkit(entity);
            if (facade instanceof InventoryHolder owner) holder = owner;
        } else if (container instanceof BlockEntity block && current(container)
                && block.getLevel() instanceof net.minecraft.server.level.ServerLevel world) {
            var state = CraftBlockState.create(world, block.getBlockPos(), false);
            if (state instanceof InventoryHolder owner) holder = owner;
        }
        if (holder != null) {
            var owned = holder.getInventory();
            if (owned instanceof CraftInventory craft && craft.getInventory() == container) return owned;
        }
        return new CraftInventory(container, holder);
    }

    public static boolean current(Container container) {
        if (container instanceof CompoundContainer combined) {
            var access = (dev.meldrite.v1201.hook.DoubleInventoryAccessMixin) (Object) combined;
            return current(access.meldrite$first()) && current(access.meldrite$second());
        }
        if (container instanceof Entity entity) return !entity.isRemoved();
        if (container instanceof BlockEntity block) {
            var level = block.getLevel();
            return level != null && !block.isRemoved() && level.hasChunkAt(block.getBlockPos())
                    && level.getBlockEntity(block.getBlockPos()) == block;
        }
        return true;
    }

    public static BooleanSupplier checkpoint(Container container) {
        if (container instanceof CompoundContainer combined) {
            var access = (dev.meldrite.v1201.hook.DoubleInventoryAccessMixin) (Object) combined;
            var first = checkpoint(access.meldrite$first());
            var second = checkpoint(access.meldrite$second());
            return () -> first.getAsBoolean() && second.getAsBoolean();
        }
        if (container instanceof Entity entity) {
            var level = entity.level();
            var position = entity.position();
            return () -> current(container) && entity.level() == level && position.equals(entity.position());
        }
        if (container instanceof BlockEntity block) {
            var state = block.getBlockState();
            return () -> current(container) && block.getBlockState() == state;
        }
        return () -> current(container);
    }

    public static Offer offer(Object source, Inventory sourceInventory, Object destination,
            Inventory destinationInventory, ItemStack item, boolean sourceInitiated, BooleanSupplier current) {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("INVENTORY_TRANSFER_REQUIRES_MAIN_THREAD");
        var active = DISPATCHING.get();
        if (active.contains(source) || active.contains(destination) || !current.getAsBoolean()) return Offer.rejected();
        active.add(source);
        active.add(destination);
        try {
            var offered = CraftItemStack.asBukkitCopy(item);
            var event = new InventoryMoveItemEvent(sourceInventory, offered.clone(), destinationInventory, sourceInitiated);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !current.getAsBoolean()) return Offer.rejected();
            var selected = event.getItem();
            if (selected.getAmount() <= 0 || selected.getType().isAir()) return Offer.rejected();
            boolean modified = !offered.equals(selected);
            // An untouched event retains all native data, including Forge capabilities.
            return new Offer(true, modified ? CraftItemStack.asNMSCopy(selected) : item, modified);
        } finally {
            active.remove(source);
            active.remove(destination);
            if (active.isEmpty()) DISPATCHING.remove();
        }
    }

    public static Move prepare(Container source, int slot, Container destination, boolean sourceInitiated) {
        return prepare(source, slot, destination, inventory(destination), sourceInitiated,
                checkpoint(destination));
    }

    public static Move prepare(Container source, int slot, Object destination, Inventory destinationInventory,
            boolean sourceInitiated, BooleanSupplier destinationCurrent) {
        var move = new Move(source, slot, destinationCurrent);
        var scope = PUSH.get();
        var cached = sourceInitiated && scope != null && scope.source == source ? scope.moves.get(slot) : null;
        if (cached != null && sameDestination(cached.destination, destination) && cached.current.getAsBoolean()
                && ItemStack.matches(cached.sourceSnapshot, move.snapshot) && move.sourceUnchanged()) {
            move.offer = cached.offer.copy();
            return move;
        }
        var offered = move.snapshot.copy();
        offered.setCount(Math.min(1, offered.getCount()));
        move.offer = offer(source, inventory(source), destination, destinationInventory, offered, sourceInitiated,
                move::sourceUnchanged);
        if (sourceInitiated && scope != null && scope.source == source) {
            scope.moves.put(slot, new CachedOffer(destination, move.snapshot, destinationCurrent, move.offer.copy()));
        }
        return move;
    }

    private static boolean sameDestination(Object first, Object second) {
        if (first == second) return true;
        if (!(first instanceof CompoundContainer left) || !(second instanceof CompoundContainer right)) return false;
        var leftAccess = (dev.meldrite.v1201.hook.DoubleInventoryAccessMixin) (Object) left;
        var rightAccess = (dev.meldrite.v1201.hook.DoubleInventoryAccessMixin) (Object) right;
        return leftAccess.meldrite$first() == rightAccess.meldrite$first()
                && leftAccess.meldrite$second() == rightAccess.meldrite$second()
                || leftAccess.meldrite$first() == rightAccess.meldrite$second()
                && leftAccess.meldrite$second() == rightAccess.meldrite$first();
    }

    public static PushScope beginPush(Container source) {
        var scope = new PushScope(source, PUSH.get());
        PUSH.set(scope);
        return scope;
    }

    public static void cooldown(Container initiator) {
        if (initiator instanceof HopperBlockEntity hopper) {
            ((dev.meldrite.v1201.hook.HopperMinecartPaperAccessMixin) hopper).meldrite$setCooldown(8);
        } else if (initiator instanceof HopperMinecartCooldownAccess minecart) {
            minecart.meldrite$setPickupCooldown(4);
        }
    }

    public static boolean pickup(Container destination, ItemEntity item, BooleanSupplier original) {
        if (!NativeEntityExtensions.eventsAvailable()
                || InventoryPickupItemEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return original.getAsBoolean();
        }
        NativeEntityExtensions.requireThread(item);
        var active = DISPATCHING.get();
        if (active.contains(destination) || active.contains(item) || item.isRemoved() || !current(destination)) return false;
        var level = item.level();
        var position = item.position();
        var destinationCurrent = checkpoint(destination);
        active.add(destination);
        active.add(item);
        try {
            var event = new InventoryPickupItemEvent(inventory(destination),
                    (org.bukkit.entity.Item) NativeEntityExtensions.bukkit(item));
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || item.isRemoved() || item.level() != level
                    || !position.equals(item.position()) || !destinationCurrent.getAsBoolean()) return false;
            return original.getAsBoolean();
        } finally {
            active.remove(destination);
            active.remove(item);
            if (active.isEmpty()) DISPATCHING.remove();
        }
    }

    public record Offer(boolean accepted, ItemStack item, boolean modified) {
        private static Offer rejected() { return new Offer(false, ItemStack.EMPTY, false); }
        private Offer copy() { return new Offer(accepted, item.copy(), modified); }
    }

    private record CachedOffer(Object destination, ItemStack sourceSnapshot, BooleanSupplier current, Offer offer) { }

    /** Shares a dispatched decision with Forge's subsequent vanilla-container fallback. */
    public static final class PushScope implements AutoCloseable {
        private final Container source;
        private final PushScope previous;
        private final Map<Integer, CachedOffer> moves = new HashMap<>();

        private PushScope(Container source, PushScope previous) {
            this.source = source;
            this.previous = previous;
        }

        @Override public void close() {
            if (previous == null) PUSH.remove(); else PUSH.set(previous);
        }
    }

    /** Captures only the source slot that the native algorithm has selected. */
    public static final class Move {
        private final Container source;
        private final int slot;
        private final ItemStack reference;
        private final ItemStack snapshot;
        private final BooleanSupplier sourceCurrent;
        private final BooleanSupplier destinationCurrent;
        private ItemStack remainingReference;
        private ItemStack remainingSnapshot;
        private Offer offer;

        private Move(Container source, int slot, BooleanSupplier destinationCurrent) {
            this.source = source;
            this.slot = slot;
            this.reference = source.getItem(slot);
            this.snapshot = reference.copy();
            this.sourceCurrent = checkpoint(source);
            this.destinationCurrent = destinationCurrent;
        }

        public Offer offer() { return offer; }

        public boolean sourceUnchanged() {
            return sourceCurrent.getAsBoolean() && destinationCurrent.getAsBoolean()
                    && source.getItem(slot) == reference && ItemStack.matches(reference, snapshot);
        }

        public void extracted() {
            remainingReference = source.getItem(slot);
            remainingSnapshot = remainingReference.copy();
        }

        public boolean canRestore() {
            return !offer.modified() && remainingSnapshot != null && current(source)
                    && source.getItem(slot) == remainingReference && ItemStack.matches(remainingReference, remainingSnapshot);
        }
    }
}
