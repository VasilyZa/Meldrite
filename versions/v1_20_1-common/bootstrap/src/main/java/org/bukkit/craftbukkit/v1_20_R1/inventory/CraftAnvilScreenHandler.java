package org.bukkit.craftbukkit.v1_20_R1.inventory;

import dev.meldrite.v1201.hook.ForgingScreenHandlerPaperAccessMixin;
import net.minecraft.world.ContainerListener;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The vanilla anvil algorithm operating on a Bukkit-created inventory. */
public final class CraftAnvilScreenHandler extends AnvilMenu {
    private final CraftInventoryAnvil inventory;
    private final String title;
    private final ContainerListener inputListener = this::slotsChanged;

    public CraftAnvilScreenHandler(int syncId, Inventory playerInventory,
            CraftInventoryAnvil inventory, String title) {
        super(syncId, playerInventory, ContainerLevelAccess.NULL);
        this.inventory = java.util.Objects.requireNonNull(inventory, "inventory");
        this.title = java.util.Objects.requireNonNull(title, "title");
        var access = (ForgingScreenHandlerPaperAccessMixin) (Object) this;
        access.meldrite$setInput(inventory.getIngredientsInventory());
        access.meldrite$setOutput((ResultContainer) inventory.getResultInventory());
        for (int index = 0; index < 2; index++) {
            Slot original = getSlot(index);
            replaceSlot(index, new Slot(inventory.getIngredientsInventory(), index, original.x, original.y));
        }
        int resultIndex = getResultSlot();
        Slot result = getSlot(resultIndex);
        replaceSlot(resultIndex, new Slot(inventory.getResultInventory(), result.getContainerSlot(), result.x, result.y) {
            @Override public boolean mayPlace(ItemStack stack) { return false; }
            @Override public boolean mayPickup(Player player) {
                return CraftAnvilScreenHandler.this.mayPickup(player, hasItem());
            }
            @Override public void onTake(Player player, ItemStack stack) {
                CraftAnvilScreenHandler.this.onTake(player, stack);
            }
        });
        inventory.bind(this);
        ((SimpleContainer) inventory.getIngredientsInventory()).addListener(inputListener);
        inventory.getIngredientsInventory().startOpen(playerInventory.player);
    }

    private void replaceSlot(int index, Slot replacement) {
        replacement.index = index;
        slots.set(index, replacement);
    }

    public CraftInventoryAnvil getCraftInventory() { return inventory; }
    public String getTitle() { return title; }

    @Override public void removed(Player player) {
        try {
            super.removed(player);
        } finally {
            ((SimpleContainer) inventory.getIngredientsInventory()).removeListener(inputListener);
            inventory.getIngredientsInventory().stopOpen(player);
            inventory.unbind(this);
        }
    }
}
