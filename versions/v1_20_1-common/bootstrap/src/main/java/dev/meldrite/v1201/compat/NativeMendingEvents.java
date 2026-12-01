package dev.meldrite.v1201.compat;

import java.util.function.IntUnaryOperator;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.CraftEquipmentSlot;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.event.player.PlayerItemMendEvent;

/** Shared mending event construction for native orbs and Paper's explicit mending API. */
public final class NativeMendingEvents {
    private NativeMendingEvents() { }

    public static PlayerItemMendEvent dispatch(ServerPlayer player, ExperienceOrb orb, ItemStack item,
            EquipmentSlot slot, int repair, IntUnaryOperator durabilityToXp) {
        NativeEntityExtensions.requireThread(player);
        var event = new PlayerItemMendEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                CraftItemStack.asCraftMirror(item), CraftEquipmentSlot.getSlot(slot),
                (org.bukkit.entity.ExperienceOrb) NativeEntityExtensions.bukkit(orb), repair, durabilityToXp);
        Bukkit.getPluginManager().callEvent(event);
        return event;
    }
}
