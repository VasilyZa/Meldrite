package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootDataId;
import net.minecraft.world.level.storage.loot.LootDataManager;
import net.minecraft.world.level.storage.loot.LootDataType;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.v1_20_R1.CraftLootTable;
import org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.entity.HumanEntity;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** Inventory loot events run after native generation and before native slot selection. */
public final class NativeLootGenerateEvents {
    private static final ThreadLocal<Fill> FILLS = new ThreadLocal<>();

    private NativeLootGenerateEvents() { }

    public static void fillInventory(CraftLootTable table, Container container, Inventory inventory,
                                     LootParams parameters, long seed, org.bukkit.loot.LootContext context) {
        Fill previous = FILLS.get();
        FILLS.set(new Fill(table.getHandle(), container, table, inventory, context));
        try {
            table.getHandle().fill(container, parameters, seed);
        } finally {
            restore(previous);
        }
    }

    public static void withFill(LootTable table, Container container, Runnable operation) {
        Fill previous = FILLS.get();
        Fill current = previous;
        if (current == null || current.entered || current.table != table || current.container != container) {
            current = new Fill(table, container, null, null, null);
        }
        // Consume the Bukkit origin before generation, including Forge modifier callbacks.
        current.entered = true;
        FILLS.set(current);
        try {
            operation.run();
        } finally {
            restore(previous);
        }
    }

    public static boolean generate(LootTable table, Container container, LootContext context, List<ItemStack> loot) {
        Fill current = FILLS.get();
        if (current == null || !current.entered || current.table != table || current.container != container) {
            throw new IllegalStateException("LOOT_GENERATION_SCOPE_MISSING");
        }
        if (!NativeEntityExtensions.eventsAvailable()) return true;
        NativeEntityExtensions.requireThread(context.getLevel());

        Entity entity = context.getParamOrNull(LootContextParams.THIS_ENTITY);
        var origin = context.getParamOrNull(LootContextParams.ORIGIN);
        if (origin == null && entity == null && current.context == null) return true;
        CraftLootTable bukkitTable = current.bukkitTable;
        if (bukkitTable == null) bukkitTable = registeredTable(table, context.getLevel().getServer().getLootData());
        if (bukkitTable == null) return true;

        var world = NativeEntityExtensions.world(context.getLevel());
        Location location;
        if (origin != null) {
            location = new Location(world, origin.x, origin.y, origin.z);
        } else if (entity != null) {
            location = new Location(world, entity.getX(), entity.getY(), entity.getZ());
        } else {
            location = current.context.getLocation().clone();
            location.setWorld(world);
        }
        var bukkitEntity = entity == null ? null : NativeEntityExtensions.bukkit(entity);
        var builder = new org.bukkit.loot.LootContext.Builder(location).luck(context.getLuck());
        if (bukkitEntity != null) builder.lootedEntity(bukkitEntity);
        var killer = context.getParamOrNull(LootContextParams.LAST_DAMAGE_PLAYER);
        if (killer != null) builder.killer((HumanEntity) NativeEntityExtensions.bukkit(killer));
        Integer looting = context.getParamOrNull(NativeLooting.MODIFIER);
        if (looting != null) builder.lootingModifier(looting);

        InventoryHolder holder = current.inventory == null ? holder(container) : current.inventory.getHolder();
        var bukkitLoot = new ArrayList<org.bukkit.inventory.ItemStack>(loot.size());
        for (ItemStack stack : loot) bukkitLoot.add(CraftItemStack.asCraftMirror(stack.copy()));
        var event = new LootGenerateEvent(world, bukkitEntity, holder, bukkitTable, builder.build(),
                bukkitLoot, current.inventory != null);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;

        // Convert the entire accepted list before changing the native generation result.
        var replacement = new ArrayList<ItemStack>(event.getLoot().size());
        for (var stack : event.getLoot()) replacement.add(CraftItemStack.asNMSCopy(stack));
        loot.clear();
        loot.addAll(replacement);
        return true;
    }

    private static CraftLootTable registeredTable(LootTable table, LootDataManager manager) {
        if (manager.getElement(LootDataManager.EMPTY_LOOT_TABLE_KEY) == table) {
            return NativeLootTables.get(manager, BuiltInLootTables.EMPTY);
        }
        for (var key : manager.getKeys(LootDataType.TABLE)) {
            if (manager.getElement(new LootDataId<>(LootDataType.TABLE, key)) == table) {
                return NativeLootTables.get(manager, key);
            }
        }
        return null;
    }

    private static InventoryHolder holder(Container container) {
        if (container instanceof Entity entity) {
            var facade = NativeEntityExtensions.bukkit(entity);
            return facade instanceof InventoryHolder holder ? holder : null;
        }
        if (container instanceof BlockEntity block
                && block.getLevel() instanceof net.minecraft.server.level.ServerLevel world
                && !block.isRemoved() && world.hasChunkAt(block.getBlockPos())
                && world.getBlockEntity(block.getBlockPos()) == block) {
            var state = CraftBlockState.create(world, block.getBlockPos(), false);
            return state instanceof InventoryHolder holder ? holder : null;
        }
        return null;
    }

    private static void restore(Fill previous) {
        if (previous == null) FILLS.remove();
        else FILLS.set(previous);
    }

    private static final class Fill {
        private final LootTable table;
        private final Container container;
        private final CraftLootTable bukkitTable;
        private final Inventory inventory;
        private final org.bukkit.loot.LootContext context;
        private boolean entered;

        private Fill(LootTable table, Container container, CraftLootTable bukkitTable, Inventory inventory,
                     org.bukkit.loot.LootContext context) {
            this.table = table;
            this.container = container;
            this.bukkitTable = bukkitTable;
            this.inventory = inventory;
            this.context = context;
        }
    }
}
