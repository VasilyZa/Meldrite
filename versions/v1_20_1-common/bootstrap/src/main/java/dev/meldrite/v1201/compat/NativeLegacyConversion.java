package dev.meldrite.v1201.compat;

import com.mojang.serialization.Dynamic;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.ItemIdFix;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.material.MaterialData;

/** CraftLegacy's numeric conversion tables, populated through Minecraft's actual data fixer. */
@SuppressWarnings("deprecation")
public final class NativeLegacyConversion {
    private record LegacyKey(Material material, byte data) {}
    private record Tables(Map<LegacyKey, Item> items, Map<LegacyKey, BlockState> states,
                          Map<Item, LegacyKey> reverseItems, Map<Block, LegacyKey> reverseBlocks,
                          Map<BlockState, LegacyKey> reverseStates) {}
    private static final class Holder { private static final Tables TABLES = build(); }
    private NativeLegacyConversion() {}
    public static Material fromLegacy(MaterialData data, boolean itemPriority) {
        Material material = java.util.Objects.requireNonNull(data).getItemType();
        if (!material.isLegacy()) return material;
        if (material == Material.LEGACY_AIR) return Material.AIR;
        var key = new LegacyKey(material, data.getData()); var tables = Holder.TABLES;
        Item item = tables.items.get(key); BlockState state = tables.states.get(key);
        if (itemPriority && item != null) return NativeMaterialProjection.material(item);
        if (state != null) return NativeMaterialProjection.material(state.getBlock());
        if (!itemPriority && item != null) return NativeMaterialProjection.material(item);
        throw new IllegalArgumentException("UNMAPPABLE_LEGACY_MATERIAL: " + material + ":" + (data.getData() & 255));
    }
    public static Item item(Material material, short data) {
        if (!material.isLegacy()) return NativeMaterialProjection.item(material);
        if (material == Material.LEGACY_AIR) return Items.AIR;
        var key = new LegacyKey(material, (byte) data); var tables = Holder.TABLES;
        Item item = tables.items.get(key);
        if (item != null) return item;
        BlockState state = tables.states.get(key);
        if (state != null && state.getBlock().asItem() != Items.AIR) return state.getBlock().asItem();
        throw new IllegalArgumentException("UNMAPPABLE_LEGACY_ITEM: " + material + ":" + (data & 255));
    }
    public static BlockState block(Material material, byte data) {
        if (!material.isLegacy()) { MaterialData legacy = toLegacyData(material); return block(legacy.getItemType(), data); }
        if (material == Material.LEGACY_AIR) return Blocks.AIR.defaultBlockState();
        var result = Holder.TABLES.states.get(new LegacyKey(material, data));
        if (result == null) throw new IllegalArgumentException("UNMAPPABLE_LEGACY_BLOCK: " + material + ":" + (data & 255));
        return result;
    }
    public static MaterialData toLegacyData(Material material) {
        java.util.Objects.requireNonNull(material);
        if (material.isLegacy()) return new MaterialData(material);
        if (material == Material.AIR) return new MaterialData(Material.LEGACY_AIR);
        var tables = Holder.TABLES; LegacyKey key = null;
        Block block = NativeMaterialProjection.block(material);
        if (block != null) {
            key = tables.reverseStates.get(block.defaultBlockState());
            if (key == null) key = tables.reverseBlocks.get(block);
            if (key == null) key = tables.reverseItems.get(block.asItem());
        } else key = tables.reverseItems.get(NativeMaterialProjection.item(material));
        return requireLegacy(key, material.toString());
    }
    public static MaterialData toLegacyData(BlockState state) {
        Block block = state.getBlock();
        if (block == Blocks.AIR || block == Blocks.CAVE_AIR || block == Blocks.VOID_AIR) {
            return new MaterialData(Material.LEGACY_AIR);
        }
        var tables = Holder.TABLES;
        LegacyKey key = tables.reverseStates.get(state);
        if (key == null) key = tables.reverseBlocks.get(state.getBlock());
        return requireLegacy(key, state.toString());
    }
    private static MaterialData requireLegacy(LegacyKey key, String description) {
        if (key == null) throw new IllegalArgumentException("MATERIAL_HAS_NO_LEGACY_REPRESENTATION: " + description);
        return new MaterialData(key.material, key.data);
    }
    private static Tables build() {
        var items = new HashMap<LegacyKey, Item>(); var states = new HashMap<LegacyKey, BlockState>();
        var reverseItems = new HashMap<Item, LegacyKey>(); var reverseBlocks = new HashMap<Block, LegacyKey>();
        var reverseStates = new HashMap<BlockState, LegacyKey>();
        int version = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        for (Material material : Material.values()) {
            if (!material.isLegacy() || material == Material.LEGACY_AIR) continue;
            if (material.isBlock()) for (byte data = 0; data < 16; data++) {
                var converted = DataFixers.getDataFixer().update(References.BLOCK_STATE,
                        BlockStateData.getTag(material.getId() << 4 | data), 100, version);
                ResourceLocation id = ResourceLocation.tryParse(converted.get("Name").asString(""));
                if (id == null || !BuiltInRegistries.BLOCK.containsKey(id) || BuiltInRegistries.BLOCK.get(id) == Blocks.AIR) continue;
                CompoundTag tag = (CompoundTag) converted.convert(NbtOps.INSTANCE).getValue();
                BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), tag);
                var key = new LegacyKey(material, data);
                states.put(key, state); reverseStates.putIfAbsent(state, key); reverseBlocks.putIfAbsent(state.getBlock(), key);
            }
            if (material == Material.LEGACY_MONSTER_EGG) continue;
            if (ItemIdFix.getItem(material.getId()) == null) continue;
            int max = material.getMaxDurability() == 0 ? 16 : 1;
            for (byte data = 0; data < max; data++) {
                var old = new CompoundTag(); old.putInt("id", material.getId()); old.putShort("Damage", data);
                old.put("tag", new CompoundTag());
                var converted = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<Tag>(NbtOps.INSTANCE, old), -1, version);
                ResourceLocation id = ResourceLocation.tryParse(converted.get("id").asString(""));
                if (id == null) continue;
                Item item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
                if (item == null || item == Items.AIR) continue;
                var key = new LegacyKey(material, data); items.put(key, item); reverseItems.putIfAbsent(item, key);
            }
        }
        for (EntityType type : EntityType.values()) {
            if (type == EntityType.UNKNOWN || type.getTypeId() < 0 || type.getTypeId() > 120) continue;
            var nativeType = BuiltInRegistries.ENTITY_TYPE.getOptional(new ResourceLocation(type.getKey().getNamespace(), type.getKey().getKey())).orElse(null);
            SpawnEggItem egg = nativeType == null ? null : SpawnEggItem.byId(nativeType);
            if (egg == null) continue;
            var key = new LegacyKey(Material.LEGACY_MONSTER_EGG, (byte) type.getTypeId()); items.put(key, egg); reverseItems.put(egg, key);
        }
        items.put(new LegacyKey(Material.LEGACY_MONSTER_EGG, (byte) 0), Items.PIG_SPAWN_EGG);
        return new Tables(Map.copyOf(items), Map.copyOf(states), Map.copyOf(reverseItems), Map.copyOf(reverseBlocks), Map.copyOf(reverseStates));
    }
}
