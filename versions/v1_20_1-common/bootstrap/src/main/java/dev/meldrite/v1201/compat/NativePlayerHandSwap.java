package dev.meldrite.v1201.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

/** Coordinates Bukkit's proposed hands with the platform's pending native swap. */
public final class NativePlayerHandSwap {
    private NativePlayerHandSwap() { }

    public record Result(boolean cancelled, ItemStack mainHand, ItemStack offHand) { }

    public static Result dispatch(ServerPlayer player, ItemStack mainHand, ItemStack offHand) {
        if (!NativeEntityExtensions.eventsAvailable()
                || PlayerSwapHandItemsEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return new Result(false, mainHand, offHand);
        }
        NativeEntityExtensions.requireThread(player);
        var previousMain = player.getMainHandItem();
        var previousOff = player.getOffhandItem();
        var mainSnapshot = previousMain.copy();
        var offSnapshot = previousOff.copy();
        var proposedMain = CraftItemStack.asBukkitCopy(mainHand);
        var proposedOff = CraftItemStack.asBukkitCopy(offHand);
        var event = new PlayerSwapHandItemsEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                proposedMain.clone(), proposedOff.clone());
        Bukkit.getPluginManager().callEvent(event);
        boolean cancelled = event.isCancelled() || player.isRemoved()
                || player.getMainHandItem() != previousMain || player.getOffhandItem() != previousOff
                || !ItemStack.matches(previousMain, mainSnapshot) || !ItemStack.matches(previousOff, offSnapshot);
        if (cancelled) {
            player.inventoryMenu.sendAllDataToRemote();
            return new Result(true, mainHand, offHand);
        }
        var selectedMain = event.getMainHandItem();
        var selectedOff = event.getOffHandItem();
        return new Result(false, proposedMain.equals(selectedMain) ? mainHand : CraftItemStack.asNMSCopy(selectedMain),
                proposedOff.equals(selectedOff) ? offHand : CraftItemStack.asNMSCopy(selectedOff));
    }
}
