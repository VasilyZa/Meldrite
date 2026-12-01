package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.v1_20_R1.enchantments.CraftEnchantment;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.enchantments.EnchantmentOffer;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;

/** Applies plugin decisions between native offer generation and native consumption. */
public final class NativeEnchantmentEvents {
    private record Inputs(ServerPlayer player, ServerLevel world, BlockPos position, BlockState table,
                          AbstractContainerMenu openMenu, Container slots, ItemStack item, ItemStack fuel,
                          CompoundTag fuelData) {
        private static Inputs capture(ServerPlayer player, ServerLevel world, BlockPos position, Container slots) {
            ItemStack fuel = slots.getItem(1);
            return new Inputs(player, world, position.immutable(), world.getBlockState(position),
                    player.containerMenu, slots, slots.getItem(0), fuel, fuel.save(new CompoundTag()));
        }

        private boolean current() {
            return !player.isRemoved() && player.level() == world && player.containerMenu == openMenu
                    && world.getBlockState(position) == table && slots.getItem(0) == item
                    && slots.getItem(1) == fuel && fuelData.equals(fuel.save(new CompoundTag()));
        }
    }

    private NativeEnchantmentEvents() { }

    public static boolean prepareAvailable(ServerPlayer player) {
        return available(player) && PrepareItemEnchantEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    public static boolean enchantAvailable(ServerPlayer player) {
        return available(player) && EnchantItemEvent.getHandlerList().getRegisteredListeners().length != 0;
    }

    private static boolean available(ServerPlayer player) {
        return player != null && !player.isRemoved() && !player.level().isClientSide
                && NativeEntityExtensions.eventsAvailable();
    }

    public static void prepare(EnchantmentMenu menu, ServerPlayer player, ServerLevel world, BlockPos position,
                               Container slots, int[] costs, int[] clues, int[] levels,
                               int power, boolean enchantable, BooleanSupplier revisionCurrent) {
        NativeEntityExtensions.requireThread(player);
        Inputs before = Inputs.capture(player, world, position, slots);
        int[] oldCosts = costs.clone();
        int[] oldClues = clues.clone();
        int[] oldLevels = levels.clone();
        EnchantmentOffer[] offers = new EnchantmentOffer[costs.length];
        for (int index = 0; index < offers.length; index++) {
            if (costs[index] > 0 && clues[index] >= 0) {
                var nativeEnchantment = BuiltInRegistries.ENCHANTMENT.byId(clues[index]);
                offers[index] = new EnchantmentOffer(project(nativeEnchantment), levels[index], costs[index]);
            }
        }
        CraftItemStack item = CraftItemStack.asCraftMirror(before.item());
        var event = new PrepareItemEnchantEvent(
                (org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                InventoryEventBridge.bukkitView(player, menu), block(world, position), item, offers, power);
        event.setCancelled(!enchantable);
        Bukkit.getPluginManager().callEvent(event);
        if (!revisionCurrent.getAsBoolean() || !before.current() || !Arrays.equals(costs, oldCosts)
                || !Arrays.equals(clues, oldClues) || !Arrays.equals(levels, oldLevels)) return;
        if (CraftItemStack.unwrap(item) != before.item()) {
            slots.setItem(0, CraftItemStack.unwrap(item));
            return;
        }
        int[] selectedCosts = new int[costs.length];
        int[] selectedClues = new int[clues.length];
        int[] selectedLevels = new int[levels.length];
        Arrays.fill(selectedClues, -1);
        Arrays.fill(selectedLevels, -1);
        if (!event.isCancelled() && !before.item().isEmpty()) {
            for (int index = 0; index < offers.length; index++) {
                EnchantmentOffer offer = event.getOffers()[index];
                if (offer == null) continue;
                var raw = raw(offer.getEnchantment());
                selectedCosts[index] = offer.getCost();
                selectedClues[index] = BuiltInRegistries.ENCHANTMENT.getId(raw);
                selectedLevels[index] = offer.getEnchantmentLevel();
            }
        }
        System.arraycopy(selectedCosts, 0, costs, 0, costs.length);
        System.arraycopy(selectedClues, 0, clues, 0, clues.length);
        System.arraycopy(selectedLevels, 0, levels, 0, levels.length);
    }

    public static List<EnchantmentInstance> enchant(EnchantmentMenu menu, ServerPlayer player,
            ServerLevel world, BlockPos position, Container slots, ItemStack item, int button,
            int[] costs, int[] clues, int[] levels, List<EnchantmentInstance> generated,
            BooleanSupplier revisionCurrent) {
        NativeEntityExtensions.requireThread(player);
        if (player.containerMenu != menu || slots.getItem(0) != item) return List.of();
        Inputs before = Inputs.capture(player, world, position, slots);
        int[] oldCosts = costs.clone();
        int[] oldClues = clues.clone();
        int[] oldLevels = levels.clone();
        var enchants = new LinkedHashMap<Enchantment, Integer>();
        for (EnchantmentInstance entry : generated) enchants.put(project(entry.enchantment), entry.level);
        Enchantment hint = clues[button] < 0 ? null : project(BuiltInRegistries.ENCHANTMENT.byId(clues[button]));
        CraftItemStack mirror = CraftItemStack.asCraftMirror(item);
        var event = new EnchantItemEvent((org.bukkit.entity.Player) NativeEntityExtensions.bukkit(player),
                InventoryEventBridge.bukkitView(player, menu), block(world, position), mirror,
                costs[button], enchants, hint, levels[button], button);
        Bukkit.getPluginManager().callEvent(event);
        if (!revisionCurrent.getAsBoolean() || !before.current() || !Arrays.equals(costs, oldCosts)
                || !Arrays.equals(clues, oldClues) || !Arrays.equals(levels, oldLevels)) return List.of();
        if (CraftItemStack.unwrap(mirror) != item) {
            slots.setItem(0, CraftItemStack.unwrap(mirror));
            return List.of();
        }
        if (event.isCancelled() || item.isEmpty()) return List.of();
        if (!player.getAbilities().instabuild && (player.experienceLevel < button + 1
                || player.experienceLevel < event.getExpLevelCost() || before.fuel().getCount() < button + 1)) {
            return List.of();
        }
        var selected = new ArrayList<EnchantmentInstance>(event.getEnchantsToAdd().size());
        for (var entry : event.getEnchantsToAdd().entrySet()) {
            int level = Objects.requireNonNull(entry.getValue(), "EnchantItemEvent enchantment level");
            if (level <= 0) throw new IllegalArgumentException("INVALID_PLUGIN_ENCHANTMENT_LEVEL: " + level);
            selected.add(new EnchantmentInstance(raw(entry.getKey()), level));
        }
        return selected;
    }

    private static org.bukkit.block.Block block(ServerLevel world, BlockPos position) {
        return NativeEntityExtensions.world(world).getBlockAt(position.getX(), position.getY(), position.getZ());
    }

    private static Enchantment project(net.minecraft.world.item.enchantment.Enchantment enchantment) {
        var key = BuiltInRegistries.ENCHANTMENT.getKey(Objects.requireNonNull(enchantment,
                "Unknown native enchantment offer"));
        if (key == null) throw new IllegalArgumentException("UNREGISTERED_NATIVE_ENCHANTMENT: " + enchantment);
        return Objects.requireNonNull(Enchantment.getByKey(new NamespacedKey(key.getNamespace(), key.getPath())),
                "Native enchantment has no Bukkit projection: " + key);
    }

    private static net.minecraft.world.item.enchantment.Enchantment raw(Enchantment enchantment) {
        var raw = CraftEnchantment.getRaw(Objects.requireNonNull(enchantment, "Plugin enchantment"));
        if (raw == null || BuiltInRegistries.ENCHANTMENT.getId(raw) < 0) {
            throw new UnsupportedOperationException("ENCHANTMENT_HAS_NO_NATIVE_BINDING: " + enchantment.getKey());
        }
        return raw;
    }
}
