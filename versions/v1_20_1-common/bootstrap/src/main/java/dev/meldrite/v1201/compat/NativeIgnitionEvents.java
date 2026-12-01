package dev.meldrite.v1201.compat;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.bukkit.event.block.BlockIgniteEvent;

/** Shares ignition decisions while each native caller retains its placement algorithm. */
public final class NativeIgnitionEvents {
    public record ItemUse(boolean allowed, boolean unchangedItem) { }
    private record Target(ServerLevel world, BlockPos pos) { }
    private static final ThreadLocal<Set<Target>> ACTIVE = new ThreadLocal<>();

    private NativeIgnitionEvents() { }

    public static ItemUse itemUse(UseOnContext context, BlockPos target, BlockIgniteEvent.IgniteCause cause) {
        if (!(context.getLevel() instanceof ServerLevel) || !NativeEntityExtensions.eventsAvailable()) {
            return new ItemUse(true, true);
        }
        ItemStack item = context.getItemInHand();
        ItemStack before = item.copy();
        var player = context.getPlayer();
        var position = player == null ? null : player.position();
        boolean allowed = allow(context.getLevel(), target, cause, player, null);
        boolean unchanged = context.getItemInHand() == item && ItemStack.matches(item, before)
                && (player == null || !player.isRemoved() && player.level() == context.getLevel()
                && player.position().equals(position) && player.getItemInHand(context.getHand()) == item);
        return new ItemUse(allowed && unchanged, unchanged);
    }

    public static boolean allow(Level level, BlockPos target, BlockIgniteEvent.IgniteCause cause,
            Entity source, BlockPos sourceBlock) {
        if (!(level instanceof ServerLevel world) || !NativeEntityExtensions.eventsAvailable()) return true;
        NativeEntityExtensions.requireThread(world);
        Set<Target> active = ACTIVE.get();
        if (active == null) {
            active = new HashSet<>();
            ACTIVE.set(active);
        }
        Target key = new Target(world, target.immutable());
        if (!active.add(key)) return false;
        try {
            var before = world.getBlockState(target);
            var blockEntity = world.getBlockEntity(target);
            var sourceState = sourceBlock == null ? null : world.getBlockState(sourceBlock);
            boolean sourceRemoved = source != null && source.isRemoved();
            var craftWorld = NativeEntityExtensions.world(world);
            var event = new BlockIgniteEvent(craftWorld.getBlockAt(target.getX(), target.getY(), target.getZ()),
                    cause, source == null ? null : NativeEntityExtensions.bukkit(source),
                    sourceBlock == null ? null
                            : craftWorld.getBlockAt(sourceBlock.getX(), sourceBlock.getY(), sourceBlock.getZ()));
            org.bukkit.Bukkit.getPluginManager().callEvent(event);
            return !event.isCancelled() && world.getBlockState(target) == before
                    && world.getBlockEntity(target) == blockEntity
                    && (sourceBlock == null || world.getBlockState(sourceBlock) == sourceState)
                    && (source == null || source.level() == world && source.isRemoved() == sourceRemoved);
        } finally {
            active.remove(key);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }
}
