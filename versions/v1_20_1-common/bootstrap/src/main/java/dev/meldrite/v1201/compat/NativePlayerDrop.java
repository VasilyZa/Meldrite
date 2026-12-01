package dev.meldrite.v1201.compat;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.bukkit.Bukkit;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.PlayerInventory;

/** Implements Paper's detached player drop behavior for native players. */
public final class NativePlayerDrop {
    private NativePlayerDrop() { }

    public static ItemEntity drop(net.minecraft.world.entity.player.Player player, ItemStack suppliedStack, boolean throwRandomly,
            boolean retainOwnership, boolean callEvent, RandomSource random) {
        java.util.Objects.requireNonNull(player, "player");
        java.util.Objects.requireNonNull(suppliedStack, "stack");
        java.util.Objects.requireNonNull(random, "random");
        NativeEntityExtensions.requireThread(player);
        if (suppliedStack.isEmpty()) return null;

        Level world = player.level();
        ItemStack stack = suppliedStack.copy();
        suppliedStack.setCount(0);
        ItemEntity dropped = new ItemEntity(world, player.getX(), player.getEyeY() - 0.30000001192092896D,
                player.getZ(), stack);
        dropped.setPickUpDelay(40);
        if (retainOwnership) dropped.setThrower(player.getUUID());
        setVelocity(player, dropped, throwRandomly, random);

        if (!callEvent || NativeDeathEvents.collecting(player)) return dropped;

        Player bukkitPlayer = (Player) NativeEntityExtensions.bukkit(player);
        Item bukkitItem = (Item) NativeEntityExtensions.bukkit(dropped);
        PlayerDropItemEvent event = new PlayerDropItemEvent(bukkitPlayer, bukkitItem);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) {
            restoreCancelledDrop(bukkitPlayer.getInventory(), retainOwnership, bukkitItem);
            return null;
        }

        // Paper removes a dropped filled map from the player's map tracker only
        // after listeners accept the drop. This is independent of insertion.
        if (stack.is(Items.FILLED_MAP)) {
            MapItemSavedData mapState = MapItem.getSavedData(stack, world);
            if (mapState != null) mapState.tickCarriedBy(player, stack);
        }
        return dropped;
    }

    private static void restoreCancelledDrop(PlayerInventory inventory, boolean retainOwnership, Item dropped) {
        org.bukkit.inventory.ItemStack droppedStack = dropped.getItemStack();
        org.bukkit.inventory.ItemStack heldStack = inventory.getItemInHand();
        if (retainOwnership && (heldStack == null || heldStack.getAmount() == 0)) {
            inventory.setItemInHand(droppedStack);
        } else if (retainOwnership && heldStack.isSimilar(droppedStack)
                && heldStack.getAmount() < heldStack.getMaxStackSize() && droppedStack.getAmount() == 1) {
            heldStack.setAmount(heldStack.getAmount() + 1);
            inventory.setItemInHand(heldStack);
        } else {
            inventory.addItem(droppedStack);
        }
    }

    private static void setVelocity(net.minecraft.world.entity.player.Player player, ItemEntity item, boolean throwRandomly, RandomSource random) {
        if (throwRandomly) {
            float speed = random.nextFloat() * 0.5F;
            float angle = random.nextFloat() * 6.2831855F;
            item.setDeltaMovement(-Mth.sin(angle) * speed, 0.20000000298023224D,
                    Mth.cos(angle) * speed);
            return;
        }

        float speed = 0.3F;
        float pitchSin = Mth.sin(player.getXRot() * 0.017453292F);
        float pitchCos = Mth.cos(player.getXRot() * 0.017453292F);
        float yawSin = Mth.sin(player.getYRot() * 0.017453292F);
        float yawCos = Mth.cos(player.getYRot() * 0.017453292F);
        float angle = random.nextFloat() * 6.2831855F;
        float jitter = 0.02F * random.nextFloat();
        item.setDeltaMovement(-yawSin * pitchCos * speed + Math.cos(angle) * jitter,
                -pitchSin * speed + 0.1F + (random.nextFloat() - random.nextFloat()) * 0.1F,
                yawCos * pitchCos * speed + Math.sin(angle) * jitter);
    }
}
