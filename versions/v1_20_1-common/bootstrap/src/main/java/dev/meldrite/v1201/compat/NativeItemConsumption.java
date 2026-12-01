package dev.meldrite.v1201.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.bukkit.craftbukkit.v1_20_R1.CraftEquipmentSlot;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftPlayer;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.player.PlayerItemConsumeEvent;

/** One consumption attempt, including the item identity held before plugin callbacks. */
public record NativeItemConsumption(ServerPlayer player, InteractionHand hand, ItemStack original,
        ItemStack snapshot, org.bukkit.inventory.ItemStack offered, PlayerItemConsumeEvent event, long revision) {
    public static NativeItemConsumption prepare(ServerPlayer player, long revision) {
        NativeEntityExtensions.requireThread(player);
        var item = player.getUseItem();
        var hand = player.getUsedItemHand();
        var snapshot = item.copy();
        var offered = CraftItemStack.asBukkitCopy(snapshot);
        var event = new PlayerItemConsumeEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                offered.clone(), CraftEquipmentSlot.getHand(hand));
        return new NativeItemConsumption(player, hand, item, snapshot, offered, event, revision);
    }

    public boolean sameUse() {
        return !player.isRemoved() && player.isUsingItem()
                && player.getUsedItemHand() == hand && player.getUseItem() == original;
    }

    public boolean unchangedInventory() {
        return player.getItemInHand(hand) == original && ItemStack.matches(original, snapshot);
    }

    public ItemStack consumedItem() {
        var selected = event.getItem();
        return offered.equals(selected) ? original : CraftItemStack.asNMSCopy(selected);
    }

    public void resynchronize() {
        player.inventoryMenu.sendAllDataToRemote();
        ((CraftPlayer) NativeEntityExtensions.bukkit(player)).sendHealthUpdate();
    }
}
