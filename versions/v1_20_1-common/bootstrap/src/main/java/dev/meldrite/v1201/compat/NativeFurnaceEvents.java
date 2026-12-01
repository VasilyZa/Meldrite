package dev.meldrite.v1201.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftCookingRecipe;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.FurnaceSmeltEvent;
import org.bukkit.event.inventory.FurnaceStartSmeltEvent;
import org.bukkit.inventory.CookingRecipe;

/** Plugin decisions around the native furnace's fuel and recipe commit operations. */
public final class NativeFurnaceEvents {
    private static final ThreadLocal<Tick> CURRENT = new ThreadLocal<>();

    public record Fuel(int duration, boolean consume, boolean abort) { }

    private NativeFurnaceEvents() { }

    public static boolean available(AbstractFurnaceBlockEntity furnace) {
        return furnace.getLevel() instanceof ServerLevel && NativeEntityExtensions.eventsAvailable()
                && (FurnaceBurnEvent.getHandlerList().getRegisteredListeners().length != 0
                    || FurnaceStartSmeltEvent.getHandlerList().getRegisteredListeners().length != 0
                    || FurnaceSmeltEvent.getHandlerList().getRegisteredListeners().length != 0);
    }

    /** Binds Fabric's static burn method to its actual ticking block entity. */
    public static Tick begin(AbstractFurnaceBlockEntity furnace) {
        NativeEntityExtensions.requireThread((ServerLevel) furnace.getLevel());
        for (Tick active = CURRENT.get(); active != null; active = active.previous) {
            if (active.furnace == furnace) throw new IllegalStateException("FURNACE_TICK_REENTRANT");
        }
        Tick tick = new Tick(furnace, CURRENT.get());
        CURRENT.set(tick);
        return tick;
    }

    public static final class Tick implements AutoCloseable {
        private final AbstractFurnaceBlockEntity furnace;
        private final Tick previous;
        private Recipe<?> observedRecipe;
        private ItemStack observedResult;

        private Tick(AbstractFurnaceBlockEntity furnace, Tick previous) {
            this.furnace = furnace;
            this.previous = previous;
        }

        @Override public void close() {
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
        }
    }

    /** Uses an already evaluated native result so custom assemble logic retains its original call count. */
    public static ItemStack observeResult(Recipe<?> recipe, ItemStack result) {
        Tick tick = CURRENT.get();
        if (tick != null) {
            tick.observedRecipe = recipe;
            tick.observedResult = result;
        }
        return result;
    }

    public static Fuel fuel(AbstractFurnaceBlockEntity furnace, ItemStack fuel, int duration) {
        if (CURRENT.get() == null || FurnaceBurnEvent.getHandlerList().getRegisteredListeners().length == 0) {
            return new Fuel(duration, true, false);
        }
        var snapshot = new Snapshot(furnace);
        if (!snapshot.current() || furnace.getItem(1) != fuel) return new Fuel(duration, false, true);
        var event = new FurnaceBurnEvent(block(furnace), CraftItemStack.asCraftMirror(fuel), duration);
        Bukkit.getPluginManager().callEvent(event);
        return new Fuel(event.getBurnTime(), event.isBurning() && event.willConsumeFuel(),
                event.isCancelled() || !snapshot.current());
    }

    public static boolean start(AbstractFurnaceBlockEntity furnace, Recipe<?> recipe) {
        if (CURRENT.get() == null || furnace.cookingProgress != 0 || recipe == null
                || FurnaceStartSmeltEvent.getHandlerList().getRegisteredListeners().length == 0) return true;
        Tick tick = CURRENT.get();
        CookingRecipe<?> cooking = cooking(recipe, tick.observedRecipe == recipe ? tick.observedResult : null);
        if (cooking == null) return true;
        var snapshot = new Snapshot(furnace);
        var event = new FurnaceStartSmeltEvent(block(furnace), CraftItemStack.asCraftMirror(furnace.getItem(0)),
                cooking, furnace.cookingTotalTime);
        Bukkit.getPluginManager().callEvent(event);
        if (!snapshot.current() || !currentRecipe(furnace, recipe)) return false;
        furnace.cookingTotalTime = Math.max(1, event.getTotalCookTime());
        return true;
    }

    /** A null result vetoes the current smelt before any native slot changes. */
    public static ItemStack smelt(Recipe<?> recipe, ItemStack proposed, int capacity) {
        Tick tick = CURRENT.get();
        if (tick == null || FurnaceSmeltEvent.getHandlerList().getRegisteredListeners().length == 0) return proposed;
        AbstractFurnaceBlockEntity furnace = tick.furnace;
        var snapshot = new Snapshot(furnace);
        CookingRecipe<?> cooking = cooking(recipe, proposed);
        var event = new FurnaceSmeltEvent(block(furnace), CraftItemStack.asCraftMirror(furnace.getItem(0)),
                CraftItemStack.asBukkitCopy(proposed), cooking);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled() || !snapshot.current() || !currentRecipe(furnace, recipe)) return null;
        ItemStack selected = CraftItemStack.asNMSCopy(event.getResult());
        if (selected.isEmpty()) return ItemStack.EMPTY;
        ItemStack output = furnace.getItem(2);
        if (!output.isEmpty() && !ItemStack.isSameItemSameTags(output, selected)) return null;
        int limit = Math.min(capacity, selected.getMaxStackSize());
        if (!output.isEmpty()) limit = Math.min(limit, output.getMaxStackSize());
        return (long) output.getCount() + selected.getCount() <= limit ? selected : null;
    }

    private static CookingRecipe<?> cooking(Recipe<?> recipe, ItemStack evaluated) {
        if (recipe instanceof AbstractCookingRecipe cooking) {
            return evaluated == null
                    ? CraftCookingRecipe.fromMinecraftIfSupported(cooking, NativeRecipes.server().registryAccess())
                    : CraftCookingRecipe.fromMinecraftIfSupported(cooking, evaluated);
        }
        return null;
    }

    private static org.bukkit.block.Block block(AbstractFurnaceBlockEntity furnace) {
        var pos = furnace.getBlockPos();
        return NativeEntityExtensions.world((ServerLevel) furnace.getLevel()).getBlockAt(pos.getX(), pos.getY(), pos.getZ());
    }

    private static boolean currentRecipe(AbstractFurnaceBlockEntity furnace, Recipe<?> recipe) {
        return furnace.getLevel().getRecipeManager().byKey(recipe.getId()).orElse(null) == recipe;
    }

    private static final class Snapshot {
        private final AbstractFurnaceBlockEntity furnace;
        private final ServerLevel world;
        private final BlockState state;
        private final ItemStack[] items = new ItemStack[3];
        private final CompoundTag[] data = new CompoundTag[3];
        private final int burnTime;
        private final int progress;
        private final int totalTime;

        private Snapshot(AbstractFurnaceBlockEntity furnace) {
            this.furnace = furnace;
            world = (ServerLevel) furnace.getLevel();
            state = world.getBlockState(furnace.getBlockPos());
            burnTime = furnace.litTime;
            progress = furnace.cookingProgress;
            totalTime = furnace.cookingTotalTime;
            for (int slot = 0; slot < 3; slot++) {
                items[slot] = furnace.getItem(slot);
                data[slot] = items[slot].save(new CompoundTag());
            }
        }

        private boolean current() {
            var pos = furnace.getBlockPos();
            if (furnace.isRemoved() || furnace.getLevel() != world || !world.hasChunkAt(pos)
                    || world.getBlockEntity(pos) != furnace || world.getBlockState(pos) != state
                    || furnace.litTime != burnTime || furnace.cookingProgress != progress
                    || furnace.cookingTotalTime != totalTime) return false;
            for (int slot = 0; slot < 3; slot++) {
                if (furnace.getItem(slot) != items[slot] || !data[slot].equals(items[slot].save(new CompoundTag()))) return false;
            }
            return true;
        }
    }
}
