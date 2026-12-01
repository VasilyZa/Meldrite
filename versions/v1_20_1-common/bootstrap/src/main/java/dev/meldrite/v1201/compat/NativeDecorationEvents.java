package dev.meldrite.v1201.compat;
import org.bukkit.event.hanging.HangingBreakEvent;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import io.papermc.paper.event.player.PlayerItemFrameChangeEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
public final class NativeDecorationEvents {
    private NativeDecorationEvents() {}
    public static boolean canBreak(HangingEntity entity, DamageSource source, HangingBreakEvent.RemoveCause cause) {
        if (!NativeEntityExtensions.eventsAvailable() || !NativeEntityExtensions.state(entity).meldrite$isTracked()) return true;
        Entity damager = source == null ? null : source.isIndirect() ? source.getEntity() : source.getDirectEntity();
        var api = (org.bukkit.entity.Hanging) NativeEntityExtensions.bukkit(entity);
        HangingBreakEvent event = damager == null ? new HangingBreakEvent(api, cause) : new HangingBreakByEntityEvent(api, NativeEntityExtensions.bukkit(damager), cause);
        org.bukkit.Bukkit.getPluginManager().callEvent(event); return !event.isCancelled() && !entity.isRemoved();
    }
    public static PlayerItemFrameChangeEvent itemChange(ItemFrame frame, Player player, net.minecraft.world.item.ItemStack item, PlayerItemFrameChangeEvent.ItemFrameChangeAction action) {
        if (!NativeEntityExtensions.eventsAvailable() || !NativeEntityExtensions.state(frame).meldrite$isTracked()) return null;
        var event = new PlayerItemFrameChangeEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player), (org.bukkit.entity.ItemFrame) NativeEntityExtensions.bukkit(frame), org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack.asBukkitCopy(item), action);
        org.bukkit.Bukkit.getPluginManager().callEvent(event); return event;
    }
}
