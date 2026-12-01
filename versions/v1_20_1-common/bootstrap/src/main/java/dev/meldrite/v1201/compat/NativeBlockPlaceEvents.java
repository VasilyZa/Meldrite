package dev.meldrite.v1201.compat;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import org.bukkit.block.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Dispatches the placement decision while the native caller still owns commit and rollback. */
public final class NativeBlockPlaceEvents {
    private NativeBlockPlaceEvents() { }

    public static boolean cancelled(ServerPlayer player, InteractionHand hand, BlockPos clicked,
            List<BlockState> replaced, boolean platformCancelled) {
        if (!NativeEntityExtensions.eventsAvailable()) return platformCancelled;
        NativeEntityExtensions.requireThread(player);
        if (replaced.isEmpty()) throw new IllegalArgumentException("Block placement has no captured states");
        var world = NativeEntityExtensions.world(player.serverLevel());
        var against = world.getBlockAt(clicked.getX(), clicked.getY(), clicked.getZ());
        var item = CraftItemStack.asBukkitCopy(player.getItemInHand(hand));
        var actor = (Player) NativeEntityExtensions.bukkit(player);
        var slot = hand == InteractionHand.MAIN_HAND ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
        BlockPlaceEvent event = replaced.size() == 1
                ? new BlockPlaceEvent(replaced.get(0).getBlock(), replaced.get(0), against, item, actor, true, slot)
                : new BlockMultiPlaceEvent(replaced, against, item, actor, true, slot);
        event.setCancelled(platformCancelled);
        actor.getServer().getPluginManager().callEvent(event);
        return platformCancelled || event.isCancelled() || !event.canBuild();
    }
}
