package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Level;
import org.bukkit.Bukkit;
import org.bukkit.block.BlockState;
import org.bukkit.event.block.BlockDropItemEvent;

/** Owns item-drop policy for one synchronous native break, including nested calls and failures. */
public final class NativeBlockBreakContext implements AutoCloseable {
    private static final ThreadLocal<NativeBlockBreakContext> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<NativeBlockBreakContext> DROPS = new ThreadLocal<>();
    private final NativeBlockBreakContext previous;
    private final ServerPlayer player;
    private final ServerLevel world;
    private final BlockPos position;
    private final BlockState before;
    private final List<PendingDrop> pending = new ArrayList<>();
    private boolean dropItems = true;
    private boolean approved;
    private boolean finished;

    private record PendingDrop(ItemEntity item, Predicate<ItemEntity> publish) { }

    private NativeBlockBreakContext(ServerPlayer player, BlockPos position) {
        NativeEntityExtensions.requireThread(player);
        this.previous = CURRENT.get();
        this.player = player;
        this.world = player.serverLevel();
        this.position = position.immutable();
        this.before = NativeEntityExtensions.eventsAvailable()
                && BlockDropItemEvent.getHandlerList().getRegisteredListeners().length != 0
                ? NativeEntityExtensions.world(world).getBlockAt(position.getX(), position.getY(), position.getZ()).getState()
                : null;
        CURRENT.set(this);
    }

    public static NativeBlockBreakContext open(ServerPlayer player, BlockPos position) {
        return new NativeBlockBreakContext(player, position);
    }

    public static NativeBlockBreakContext current(ServerPlayer player, BlockPos position) {
        NativeBlockBreakContext context = CURRENT.get();
        return context != null && context.player == player && context.position.equals(position) ? context : null;
    }

    public void dropItems(boolean allowed) {
        dropItems = allowed;
    }

    public void approved() {
        approved = true;
    }

    public static boolean suppresses(Level level, BlockPos position) {
        NativeBlockBreakContext context = CURRENT.get();
        return context != null && !context.dropItems && context.world == level
                && context.position.equals(position);
    }

    /** Limits capture to drops emitted through the native block helpers at this position. */
    public static void drops(Level world, BlockPos position, Runnable original) {
        NativeBlockBreakContext context = CURRENT.get();
        NativeBlockBreakContext previous = DROPS.get();
        if (context != null && context.before != null && context.approved && context.dropItems && !context.finished
                && context.world == world && context.position.equals(position)) DROPS.set(context);
        else DROPS.remove();
        try {
            original.run();
        } finally {
            if (previous == null) DROPS.remove(); else DROPS.set(previous);
        }
    }

    public static boolean defer(Level world, Entity entity, Predicate<ItemEntity> publish) {
        NativeBlockBreakContext context = DROPS.get();
        if (context == null || context.finished || context.world != world || !(entity instanceof ItemEntity item)) {
            return false;
        }
        context.pending.add(new PendingDrop(item, publish));
        return true;
    }

    public boolean complete(boolean result) {
        finished = true;
        if (!result || pending.isEmpty() || before == null) return result;
        NativeEntityExtensions.requireThread(world);
        var items = new ArrayList<org.bukkit.entity.Item>(pending.size());
        Set<org.bukkit.entity.Item> candidates = Collections.newSetFromMap(new IdentityHashMap<>());
        for (PendingDrop drop : pending) {
            var item = (org.bukkit.entity.Item) NativeEntityExtensions.bukkit(drop.item());
            items.add(item);
            candidates.add(item);
        }
        var event = new BlockDropItemEvent(before.getBlock(), before,
                (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player), items);
        Bukkit.getPluginManager().callEvent(event);
        Set<org.bukkit.entity.Item> selected = Collections.newSetFromMap(new IdentityHashMap<>());
        for (org.bukkit.entity.Item item : items) {
            if (!candidates.contains(item) || !selected.add(item)) {
                throw new IllegalArgumentException("BLOCK_DROP_EVENT_REQUIRES_UNIQUE_CAPTURED_ITEMS");
            }
        }
        // The API permits removing captured items. Item edits keep their native object and capabilities.
        pending.removeIf(drop -> event.isCancelled()
                || !selected.contains((org.bukkit.entity.Item) NativeEntityExtensions.bukkit(drop.item())));
        return result;
    }

    private void publish() {
        RuntimeException failure = null;
        for (PendingDrop drop : pending) {
            if (drop.item().isRemoved() || NativeEntityExtensions.state(drop.item()).meldrite$isTracked()) continue;
            try {
                if (drop.item().level() != world) throw new IllegalStateException("BLOCK_DROP_WORLD_CHANGED");
                drop.publish().test(drop.item());
            } catch (RuntimeException exception) {
                if (failure == null) failure = exception; else failure.addSuppressed(exception);
            }
        }
        pending.clear();
        if (failure != null) throw failure;
    }

    @Override
    public void close() {
        finished = true;
        if (previous == null) CURRENT.remove();
        else CURRENT.set(previous);
        // An interrupted native break still releases drops it already produced.
        publish();
    }
}
