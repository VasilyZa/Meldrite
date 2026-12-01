package org.bukkit.craftbukkit.v1_20_R1.block;

import dev.meldrite.v1201.compat.NativeCampfireCookingAccess;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.CampfireBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.inventory.ItemStack;

public final class CraftCampfire extends CraftBlockEntityState<CampfireBlockEntity> implements org.bukkit.block.Campfire {
    public CraftCampfire(ServerLevel world, BlockPos position, BlockState state, CampfireBlockEntity tile, boolean useSnapshot) {
        super(world, position, state, tile, useSnapshot);
    }

    private void checkSlot(int slot) { if (slot < 0 || slot >= getSize()) throw new IllegalArgumentException("Invalid campfire slot: " + slot); }
    @Override public int getSize() { return snapshot.getItems().size(); }
    @Override public ItemStack getItem(int slot) { checkSlot(slot); var item = snapshot.getItems().get(slot); return item.isEmpty() ? null : CraftItemStack.asCraftMirror(item); }
    @Override public void setItem(int slot, ItemStack item) { checkSlot(slot); snapshot.getItems().set(slot, CraftItemStack.asNMSCopy(item)); }
    @Override public int getCookTime(int slot) { checkSlot(slot); return snapshot.cookingProgress[slot]; }
    @Override public void setCookTime(int slot, int time) { checkSlot(slot); snapshot.cookingProgress[slot] = time; }
    @Override public int getCookTimeTotal(int slot) { checkSlot(slot); return snapshot.cookingTime[slot]; }
    @Override public void setCookTimeTotal(int slot, int time) { checkSlot(slot); snapshot.cookingTime[slot] = time; }
    @Override public void stopCooking() { for (int slot = 0; slot < getSize(); slot++) stopCooking(slot); }
    @Override public void startCooking() { for (int slot = 0; slot < getSize(); slot++) startCooking(slot); }
    @Override public boolean stopCooking(int slot) { boolean previous = isCookingDisabled(slot); ((NativeCampfireCookingAccess) snapshot).meldrite$setCookingDisabled(slot, true); return previous; }
    @Override public boolean startCooking(int slot) { boolean previous = isCookingDisabled(slot); ((NativeCampfireCookingAccess) snapshot).meldrite$setCookingDisabled(slot, false); return previous; }
    @Override public boolean isCookingDisabled(int slot) { checkSlot(slot); return ((NativeCampfireCookingAccess) snapshot).meldrite$isCookingDisabled(slot); }
}
