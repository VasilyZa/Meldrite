package dev.meldrite.v1201.compat;

import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.Vector;

/** Projects native block clicks before either the block or held item can change the world. */
public final class NativePlayerInteractionEvents {
    private NativePlayerInteractionEvents() { }

    /** Returns null only while the Bukkit facade/event environment is not available. */
    public static PlayerInteractEvent block(ServerPlayer player, InteractionHand hand, BlockPos position,
            Direction face, Vec3 hit, boolean rightClick) {
        return block(player, hand, position, face, hit, rightClick, Event.Result.DEFAULT, Event.Result.DEFAULT);
    }

    /** Carries a platform's completed event decisions into the Bukkit listener chain. */
    public static PlayerInteractEvent block(ServerPlayer player, InteractionHand hand, BlockPos position,
            Direction face, Vec3 hit, boolean rightClick, Event.Result useBlock, Event.Result useItem) {
        if (!NativeEntityExtensions.eventsAvailable()) return null;
        Objects.requireNonNull(player);
        Objects.requireNonNull(hand);
        Objects.requireNonNull(position);
        Objects.requireNonNull(face);
        NativeEntityExtensions.requireThread(player);
        var facade = (Player) NativeEntityExtensions.bukkit(player);
        var world = NativeEntityExtensions.world(player.serverLevel());
        var block = world.getBlockAt(position.getX(), position.getY(), position.getZ());
        var stack = player.getItemInHand(hand);
        // The API event owns a snapshot; a listener may replace the live hand slot.
        var item = stack.isEmpty() ? null : CraftItemStack.asBukkitCopy(stack);
        var relativeHit = hit == null ? null : new Vector(hit.x - position.getX(),
                hit.y - position.getY(), hit.z - position.getZ());
        var event = new PlayerInteractEvent(facade,
                rightClick ? Action.RIGHT_CLICK_BLOCK : Action.LEFT_CLICK_BLOCK,
                item, block, BlockFace.valueOf(face.name()),
                hand == InteractionHand.MAIN_HAND ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND, relativeHit);
        event.setUseInteractedBlock(Objects.requireNonNull(useBlock));
        event.setUseItemInHand(Objects.requireNonNull(useItem));
        facade.getServer().getPluginManager().callEvent(event);
        return event;
    }

    /** Undo client prediction without applying the cancelled block/item operation. */
    public static void resync(ServerPlayer player, BlockPos position, Direction face) {
        NativeEntityExtensions.requireThread(player);
        var world = player.serverLevel();
        player.connection.send(new ClientboundBlockUpdatePacket(position, world.getBlockState(position)));
        // Placement and tools can predict a change on the adjacent face as well.
        var adjacent = position.relative(face);
        player.connection.send(new ClientboundBlockUpdatePacket(adjacent, world.getBlockState(adjacent)));
        player.containerMenu.sendAllDataToRemote();
    }
}
