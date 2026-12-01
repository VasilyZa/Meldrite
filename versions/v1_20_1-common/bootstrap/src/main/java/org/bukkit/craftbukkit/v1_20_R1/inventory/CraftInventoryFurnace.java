package org.bukkit.craftbukkit.v1_20_R1.inventory;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import org.bukkit.block.BlastFurnace;
import org.bukkit.block.Furnace;
import org.bukkit.block.Smoker;
import org.bukkit.inventory.FurnaceInventory;

public final class CraftInventoryFurnace extends CraftInventory implements FurnaceInventory {
    private final Furnace holder;

    public CraftInventoryFurnace(Container inventory, Furnace holder) {
        super(inventory, holder);
        this.holder = holder;
    }

    @Override public org.bukkit.inventory.ItemStack getResult() { return getItem(2); }
    @Override public org.bukkit.inventory.ItemStack getFuel() { return getItem(1); }
    @Override public org.bukkit.inventory.ItemStack getSmelting() { return getItem(0); }
    @Override public void setFuel(org.bukkit.inventory.ItemStack item) { setItem(1, item); }
    @Override public void setResult(org.bukkit.inventory.ItemStack item) { setItem(2, item); }
    @Override public void setSmelting(org.bukkit.inventory.ItemStack item) { setItem(0, item); }
    @Override public Furnace getHolder() { return holder; }

    @Override public void setItem(int slot, org.bukkit.inventory.ItemStack item) {
        if (!(inventory instanceof AbstractFurnaceBlockEntity furnace) || furnace.getLevel() != null) {
            super.setItem(slot, item);
            return;
        }
        if (slot < 0 || slot >= getSize()) throw new IndexOutOfBoundsException("slot: " + slot);
        ItemStack replacement = CraftItemStack.asNMSCopy(item);
        boolean unchanged = !replacement.isEmpty() && ItemStack.isSameItemSameTags(furnace.getItem(slot), replacement);
        if (replacement.getCount() > furnace.getMaxStackSize()) replacement.setCount(furnace.getMaxStackSize());
        var nbt = furnace.saveWithoutMetadata();
        var contents = net.minecraft.core.NonNullList.withSize(getSize(), ItemStack.EMPTY);
        net.minecraft.world.ContainerHelper.loadAllItems(nbt, contents);
        contents.set(slot, replacement);
        net.minecraft.world.ContainerHelper.saveAllItems(nbt, contents);
        furnace.load(nbt);
        if (slot == 0 && !unchanged) {
            furnace.cookingProgress = 0;
            if (holder.isPlaced()) {
                var world = ((org.bukkit.craftbukkit.v1_20_R1.CraftWorld) holder.getWorld()).getHandle();
                furnace.cookingTotalTime = AbstractFurnaceBlockEntity.getTotalCookTime(world, furnace);
            }
        }
    }

    @Override public boolean isFuel(org.bukkit.inventory.ItemStack item) {
        return item != null && AbstractFurnaceBlockEntity.isFuel(CraftItemStack.asNMSCopy(item));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Override public boolean canSmelt(org.bukkit.inventory.ItemStack item) {
        if (item == null || item.getAmount() <= 0 || !(inventory instanceof AbstractFurnaceBlockEntity furnace)) return false;
        ServerLevel world = furnace.getLevel() instanceof ServerLevel live ? live
                : holder.isPlaced() ? ((org.bukkit.craftbukkit.v1_20_R1.CraftWorld) holder.getWorld()).getHandle() : null;
        if (world == null) return false;
        net.minecraft.world.SimpleContainer candidate = new net.minecraft.world.SimpleContainer(3);
        ItemStack input = CraftItemStack.asNMSCopy(item);
        candidate.setItem(0, input);
        candidate.setItem(2, furnace.getItem(2).copy());
        RecipeType<? extends AbstractCookingRecipe> recipeType = holder instanceof BlastFurnace
                ? RecipeType.BLASTING : holder instanceof Smoker ? RecipeType.SMOKING : RecipeType.SMELTING;
        return world.getRecipeManager().getRecipeFor((RecipeType) recipeType, candidate, world).isPresent();
    }
}
