package org.bukkit.craftbukkit.v1_20_R1;

import dev.meldrite.v1201.compat.NativeLooting;
import dev.meldrite.v1201.compat.NativeLootGenerateEvents;
import java.util.Collection;
import java.util.Objects;
import java.util.Random;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSet;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftHumanEntity;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.loot.LootContext;

/** Uses the loaded datapack table and native loot generator. */
public final class CraftLootTable implements org.bukkit.loot.LootTable {
    private final NamespacedKey key;
    private final net.minecraft.world.level.storage.loot.LootTable handle;
    private final LootContextParamSet parameterSet;

    public CraftLootTable(NamespacedKey key, net.minecraft.world.level.storage.loot.LootTable handle) {
        this.key = Objects.requireNonNull(key);
        this.handle = Objects.requireNonNull(handle);
        this.parameterSet = NativeLooting.parameters(handle.getParamSet());
    }
    public net.minecraft.world.level.storage.loot.LootTable getHandle() { return handle; }
    @Override public NamespacedKey getKey() { return key; }
    @Override public Collection<ItemStack> populateLoot(Random random, LootContext context) {
        var parameters = parameters(context);
        var stacks = random == null ? handle.getRandomItems(parameters) : handle.getRandomItems(parameters, random.nextLong());
        return stacks.stream().filter(stack -> !stack.isEmpty()).map(CraftItemStack::asBukkitCopy).toList();
    }
    @Override public void fillInventory(Inventory inventory, Random random, LootContext context) {
        Objects.requireNonNull(inventory); Objects.requireNonNull(random);
        var parameters = parameters(context);
        var nativeInventory = new SimpleContainer(inventory.getSize()) {
            @Override public int getContainerSize() { return inventory.getSize(); }
            @Override public int getMaxStackSize() { return inventory.getMaxStackSize(); }
            @Override public net.minecraft.world.item.ItemStack getItem(int slot) {
                return CraftItemStack.asNMSCopy(inventory.getItem(slot));
            }
            @Override public void setItem(int slot, net.minecraft.world.item.ItemStack stack) {
                var item = CraftItemStack.asBukkitCopy(stack);
                if (item.getAmount() > getMaxStackSize()) item.setAmount(getMaxStackSize());
                inventory.setItem(slot, item);
            }
        };
        // Native fill reads current slots after the event and commits only its selected slots.
        NativeLootGenerateEvents.fillInventory(this, nativeInventory, inventory, parameters, random.nextLong(), context);
    }
    private <T> void allowed(LootParams.Builder builder, LootContextParam<T> parameter, T value) { if (handle.getParamSet().isAllowed(parameter)) builder.withParameter(parameter, value); }
    private LootParams parameters(LootContext context) {
        Objects.requireNonNull(context);
        var location = context.getLocation(); location.checkFinite();
        if (!(location.getWorld() instanceof CraftWorld craftWorld)) throw new IllegalArgumentException("FOREIGN_LOOT_WORLD");
        var world = craftWorld.getHandle(); dev.meldrite.v1201.compat.NativeEntityExtensions.requireThread(world);
        var builder = new LootParams.Builder(world).withLuck(context.getLuck());
        if (context.getLootingModifier() != LootContext.DEFAULT_LOOT_MODIFIER) {
            builder.withParameter(NativeLooting.MODIFIER, context.getLootingModifier());
        }
        allowed(builder, LootContextParams.ORIGIN, new net.minecraft.world.phys.Vec3(location.getX(), location.getY(), location.getZ()));
        if (context.getLootedEntity() != null) {
            if (!(context.getLootedEntity() instanceof CraftEntity entity) || entity.getHandle().level() != world) throw new IllegalArgumentException("FOREIGN_LOOTED_ENTITY");
            allowed(builder, LootContextParams.THIS_ENTITY, entity.getHandle());
            allowed(builder, LootContextParams.DAMAGE_SOURCE, world.damageSources().generic());
            allowed(builder, LootContextParams.ORIGIN, entity.getHandle().position());
        }
        if (context.getKiller() != null) {
            if (!(context.getKiller() instanceof CraftHumanEntity killer) || killer.getHandle().level() != world) throw new IllegalArgumentException("FOREIGN_LOOT_KILLER");
            var player = killer.getHandle();
            allowed(builder, LootContextParams.KILLER_ENTITY, player);
            allowed(builder, LootContextParams.DIRECT_KILLER_ENTITY, player);
            allowed(builder, LootContextParams.DAMAGE_SOURCE, world.damageSources().playerAttack(player));
            allowed(builder, LootContextParams.LAST_DAMAGE_PLAYER, player);
            allowed(builder, LootContextParams.TOOL, player.getMainHandItem());
        }
        return builder.create(parameterSet);
    }
    @Override public boolean equals(Object object) { return object instanceof org.bukkit.loot.LootTable table && key.equals(table.getKey()); }
    @Override public int hashCode() { return key.hashCode(); }
    @Override public String toString() { return key.toString(); }
}
