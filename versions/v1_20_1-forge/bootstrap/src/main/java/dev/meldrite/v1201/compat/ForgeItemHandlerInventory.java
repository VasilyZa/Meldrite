package dev.meldrite.v1201.compat;

import java.util.HashMap;
import java.util.Objects;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.IItemHandlerModifiable;
import net.minecraftforge.items.wrapper.InvWrapper;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftInventory;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** A live capability view. Handler-owned stacks are copied before exposing them to plugins. */
public final class ForgeItemHandlerInventory extends CraftInventory {
    private final ForgeInventoryTransfers.Binding binding;

    private ForgeItemHandlerInventory(ForgeInventoryTransfers.Binding binding, InventoryHolder holder) {
        super(new HandlerContainer(binding), holder);
        this.binding = binding;
    }

    public static Inventory create(ForgeInventoryTransfers.Binding binding) {
        if (binding.handler() instanceof InvWrapper wrapper) {
            return NativeInventoryTransfers.inventory(wrapper.getInv());
        }
        InventoryHolder holder = null;
        BlockEntity owner = binding.owner();
        if (binding.current() && owner.getLevel() instanceof ServerLevel world) {
            var state = CraftBlockState.create(world, owner.getBlockPos(), false);
            if (state instanceof InventoryHolder inventoryHolder) holder = inventoryHolder;
        }
        return new ForgeItemHandlerInventory(binding, holder);
    }

    @Override
    public HashMap<Integer, org.bukkit.inventory.ItemStack> addItem(org.bukkit.inventory.ItemStack... items) {
        Objects.requireNonNull(items, "items");
        var remainingItems = new HashMap<Integer, org.bukkit.inventory.ItemStack>();
        var handler = handler();
        for (int index = 0; index < items.length; index++) {
            var remaining = CraftItemStack.asNMSCopy(Objects.requireNonNull(items[index], "item"));
            for (int slot = 0; slot < handler.getSlots() && !remaining.isEmpty(); slot++) {
                remaining = handler.insertItem(slot, remaining, false);
            }
            if (!remaining.isEmpty()) remainingItems.put(index, CraftItemStack.asBukkitCopy(remaining));
        }
        return remainingItems;
    }

    @Override
    public HashMap<Integer, org.bukkit.inventory.ItemStack> removeItem(org.bukkit.inventory.ItemStack... items) {
        Objects.requireNonNull(items, "items");
        var remainingItems = new HashMap<Integer, org.bukkit.inventory.ItemStack>();
        var handler = handler();
        for (int index = 0; index < items.length; index++) {
            var requested = Objects.requireNonNull(items[index], "item");
            int remaining = requested.getAmount();
            for (int slot = 0; slot < handler.getSlots() && remaining > 0; slot++) {
                var available = CraftItemStack.asBukkitCopy(handler.getStackInSlot(slot));
                if (requested.isSimilar(available)) {
                    remaining -= handler.extractItem(slot, remaining, false).getCount();
                }
            }
            if (remaining > 0) {
                var leftover = requested.clone();
                leftover.setAmount(remaining);
                remainingItems.put(index, leftover);
            }
        }
        return remainingItems;
    }

    @Override
    public HashMap<Integer, org.bukkit.inventory.ItemStack> removeItemAnySlot(org.bukkit.inventory.ItemStack... items) {
        return removeItem(items);
    }

    @Override
    public Location getLocation() {
        handler();
        var owner = binding.owner();
        var position = owner.getBlockPos();
        return new Location(NativeEntityExtensions.world((ServerLevel) owner.getLevel()),
                position.getX(), position.getY(), position.getZ());
    }

    private IItemHandler handler() {
        return binding.requireHandler();
    }

    private static final class HandlerContainer implements Container {
        private final ForgeInventoryTransfers.Binding binding;

        private HandlerContainer(ForgeInventoryTransfers.Binding binding) {
            this.binding = binding;
        }

        private IItemHandler handler() { return binding.requireHandler(); }

        @Override public int getContainerSize() { return handler().getSlots(); }

        @Override public boolean isEmpty() {
            var handler = handler();
            for (int slot = 0; slot < handler.getSlots(); slot++) {
                if (!handler.getStackInSlot(slot).isEmpty()) return false;
            }
            return true;
        }

        @Override public ItemStack getItem(int slot) { return handler().getStackInSlot(slot).copy(); }
        @Override public ItemStack removeItem(int slot, int amount) { return handler().extractItem(slot, amount, false); }
        @Override public ItemStack removeItemNoUpdate(int slot) { return removeItem(slot, Integer.MAX_VALUE); }

        @Override public void setItem(int slot, ItemStack item) {
            if (!(handler() instanceof IItemHandlerModifiable modifiable)) {
                throw new UnsupportedOperationException("FORGE_ITEM_HANDLER_REQUIRES_MODIFIABLE_SLOT_ACCESS");
            }
            modifiable.setStackInSlot(slot, item.copy());
            setChanged();
        }

        @Override public boolean canPlaceItem(int slot, ItemStack item) { return handler().isItemValid(slot, item); }
        @Override public void setChanged() { binding.owner().setChanged(); }
        @Override public boolean stillValid(Player player) { return binding.current() && Container.stillValidBlockEntity(binding.owner(), player); }

        @Override public void clearContent() {
            var handler = handler();
            if (!(handler instanceof IItemHandlerModifiable modifiable)) {
                throw new UnsupportedOperationException("FORGE_ITEM_HANDLER_REQUIRES_MODIFIABLE_SLOT_ACCESS");
            }
            for (int slot = 0; slot < handler.getSlots(); slot++) modifiable.setStackInSlot(slot, ItemStack.EMPTY);
            setChanged();
        }
    }
}
