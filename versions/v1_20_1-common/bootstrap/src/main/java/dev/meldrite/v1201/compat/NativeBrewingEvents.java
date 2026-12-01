package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.inventory.BrewEvent;

/** Shares the Bukkit event while each Loader retains its native brewing operation. */
public final class NativeBrewingEvents {
    private NativeBrewingEvents() { }

    public static boolean available(Level world, BlockPos position) {
        return world instanceof ServerLevel && NativeEntityExtensions.eventsAvailable()
                && world.getBlockEntity(position) instanceof BrewingStandBlockEntity;
    }

    /** Returns null when this invocation has no active Bukkit brewing stand view. */
    public static BrewEvent call(Level world, BlockPos position, List<ItemStack> outputs) {
        if (!available(world, position)) {
            return null;
        }
        var stand = (BrewingStandBlockEntity) world.getBlockEntity(position);
        var block = NativeEntityExtensions.world((ServerLevel) world)
                .getBlockAt(position.getX(), position.getY(), position.getZ());
        var holder = (org.bukkit.block.BrewingStand) block.getState(false);
        var results = new ArrayList<org.bukkit.inventory.ItemStack>(3);
        for (int slot = 0; slot < 3; slot++) {
            results.add(CraftItemStack.asCraftMirror(outputs.get(slot)));
        }
        var event = new BrewEvent(block, holder.getInventory(), results, stand.fuel);
        Bukkit.getPluginManager().callEvent(event);
        return event;
    }

    /** Applies accepted Bukkit bottle results to the native preview before its commit. */
    public static boolean applyResults(Level world, BlockPos position, List<ItemStack> outputs) {
        BrewEvent event = call(world, position, outputs);
        if (event == null) return true;
        if (event.isCancelled()) return false;
        for (int slot = 0; slot < 3; slot++) {
            outputs.set(slot, slot < event.getResults().size()
                    ? CraftItemStack.asNMSCopy(event.getResults().get(slot)) : ItemStack.EMPTY);
        }
        return true;
    }
}
