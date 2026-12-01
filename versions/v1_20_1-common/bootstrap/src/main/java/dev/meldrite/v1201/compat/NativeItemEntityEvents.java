package dev.meldrite.v1201.compat;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Objects;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemMergeEvent;

/** Decisions at the native expiry and merge boundaries, preserving native stack and Capability handling. */
public final class NativeItemEntityEvents {
    private static final ThreadLocal<Set<ItemEntity>> ACTIVE = new ThreadLocal<>();

    private NativeItemEntityEvents() { }

    private static Set<ItemEntity> active() {
        Set<ItemEntity> active = ACTIVE.get();
        if (active == null) {
            active = Collections.newSetFromMap(new IdentityHashMap<>());
            ACTIVE.set(active);
        }
        return active;
    }

    private static void release(Set<ItemEntity> active, ItemEntity entity) {
        active.remove(entity);
        if (active.isEmpty()) ACTIVE.remove();
    }

    public static boolean despawn(ItemEntity entity) {
        if (entity.level().isClientSide || !NativeEntityExtensions.eventsAvailable()
                || ItemDespawnEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        NativeEntityExtensions.requireThread(entity);
        if (entity.isRemoved()) return false;
        Set<ItemEntity> active = active();
        if (!active.add(entity)) return false;
        try {
            var world = entity.level();
            var position = entity.position();
            ItemStack reference = entity.getItem();
            CompoundTag before = reference.save(new CompoundTag());
            var state = (dev.meldrite.v1201.hook.ItemEntityStateAccessor) entity;
            int age = state.meldrite$getItemAge();
            var item = (org.bukkit.entity.Item) NativeEntityExtensions.bukkit(entity);
            var event = new ItemDespawnEvent(item, item.getLocation());
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() && !entity.isRemoved() && state.meldrite$getItemAge() == age) {
                state.meldrite$setItemAge(0);
            }
            return !event.isCancelled() && !entity.isRemoved() && entity.level() == world
                    && entity.position().equals(position) && state.meldrite$getItemAge() == age
                    && entity.getItem() == reference && before.equals(reference.save(new CompoundTag()));
        } finally {
            release(active, entity);
        }
    }

    public static boolean merge(ItemEntity target, ItemStack targetStack, ItemEntity source, ItemStack sourceStack) {
        if (target.level().isClientSide || !NativeEntityExtensions.eventsAvailable()
                || ItemMergeEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        NativeEntityExtensions.requireThread(target);
        if (target == source || target.isRemoved() || source.isRemoved() || source.level() != target.level()) return false;
        Set<ItemEntity> active = active();
        if (active.contains(target) || active.contains(source)) return false;
        active.add(target);
        active.add(source);
        try {
            var world = target.level();
            var targetPosition = target.position();
            var sourcePosition = source.position();
            CompoundTag targetBefore = targetStack.save(new CompoundTag());
            CompoundTag sourceBefore = sourceStack.save(new CompoundTag());
            var event = new ItemMergeEvent((org.bukkit.entity.Item) NativeEntityExtensions.bukkit(source),
                    (org.bukkit.entity.Item) NativeEntityExtensions.bukkit(target));
            Bukkit.getPluginManager().callEvent(event);
            var targetState = (dev.meldrite.v1201.hook.ItemEntityStateAccessor) target;
            var sourceState = (dev.meldrite.v1201.hook.ItemEntityStateAccessor) source;
            return !event.isCancelled() && !target.isRemoved() && !source.isRemoved()
                    && target.level() == world && source.level() == world
                    && target.position().equals(targetPosition) && source.position().equals(sourcePosition)
                    && targetState.meldrite$isMergable() && sourceState.meldrite$isMergable()
                    && Objects.equals(targetState.meldrite$getOwner(), sourceState.meldrite$getOwner())
                    && target.getItem() == targetStack && source.getItem() == sourceStack
                    && targetBefore.equals(targetStack.save(new CompoundTag()))
                    && sourceBefore.equals(sourceStack.save(new CompoundTag()))
                    && ItemEntity.areMergable(targetStack, sourceStack);
        } finally {
            release(active, target);
            release(active, source);
        }
    }
}
