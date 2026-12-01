package dev.meldrite.v1201.compat;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Dynamic;
import dev.meldrite.paper.facade.CraftItemStackAdapter;
import dev.meldrite.paper.facade.ItemFactoryAdapter;
import java.util.Objects;
import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.BlockStateData;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.bukkit.Material;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.entity.EntityType;

/** Native item parser, enchantment table, presentation and conversion binding. */
public final class NativeItemBridge implements CraftItemStackAdapter.Bridge, ItemFactoryAdapter.NativeBridge {
    public static void bind() {
        NativeItemBridge bridge = new NativeItemBridge();
        CraftItemStackAdapter.bind((CraftItemStackAdapter.Bridge) bridge);
        ItemFactoryAdapter.bind(bridge);
    }

    @Override public ItemStack toNative(org.bukkit.inventory.ItemStack stack) {
        if (stack instanceof CraftItemStackAdapter.NativeBacked nativeStack) return (ItemStack) nativeStack.nativeCopy();
        if (stack == null || stack.getType() == Material.LEGACY_AIR || stack.getAmount() <= 0) return ItemStack.EMPTY;
        Material material = stack.getType();
        Item item = material.isLegacy() ? null : item(material);
        if (item == net.minecraft.world.item.Items.AIR) return ItemStack.EMPTY;
        short damage = stack.getDurability();
        var itemMeta = stack.getItemMeta();
        CompoundTag metadata = NativeItemMetadata.encode(ItemFactoryAdapter.writeNativeMetadata(itemMeta));
        ItemStack result;
        if (material.isLegacy()) result = legacyStack(material, damage, stack.getAmount(), metadata);
        else {
            result = new ItemStack(item, stack.getAmount());
            if (!metadata.isEmpty()) result.setTag(metadata);
        }
        NativeItemExtensions.apply(result, ItemFactoryAdapter.writeNativeExtensions(itemMeta));
        return result;
    }

    @Override public org.bukkit.inventory.ItemStack toBukkit(Object source) {
        ItemStack stack = source == null ? ItemStack.EMPTY : ItemStack.class.cast(source);
        if (stack.isEmpty()) return new org.bukkit.inventory.ItemStack(Material.AIR);
        Material material = material(stack.getItem());
        if (material == null) return CraftItemStack.asCraftMirror(stack.copy());
        org.bukkit.inventory.ItemStack result = new org.bukkit.inventory.ItemStack(material, stack.getCount());
        var metadata = CraftItemStack.getItemMeta(stack, material);
        if (!new ItemFactoryAdapter().equals(metadata, null)) result.setItemMeta(metadata);
        return result;
    }

    @Override public CraftItemStack createItemStack(String input) {
        try {
            var parsed = ItemParser.parseForItem(BuiltInRegistries.ITEM.asLookup(), new StringReader(input));
            ItemStack stack = new ItemStack(parsed.item());
            if (parsed.nbt() != null) stack.setTag(parsed.nbt());
            return CraftItemStack.asCraftMirror(stack);
        } catch (CommandSyntaxException failure) {
            throw new IllegalArgumentException("Could not parse ItemStack: " + input, failure);
        }
    }

    @Override public CraftItemStack enchantWithLevels(org.bukkit.inventory.ItemStack original, int levels, boolean treasure, java.util.Random random) {
        ItemStack stack = CraftItemStack.asNMSCopy(original);
        if (stack.getTag() != null) stack.getTag().remove(ItemStack.TAG_ENCH);
        return CraftItemStack.asCraftMirror(EnchantmentHelper.enchantItem(new JavaRandom(random), stack, levels, treasure));
    }
    @Override public CraftItemStack ensureServerConversions(org.bukkit.inventory.ItemStack stack) { return CraftItemStack.asCraftMirror(CraftItemStack.asNMSCopy(stack)); }
    @Override public java.util.Map<String, Object> itemData(org.bukkit.inventory.ItemStack stack) {
        return NativeItemMetadata.decode(toNative(stack).save(new CompoundTag()));
    }
    @Override public org.bukkit.inventory.ItemStack itemFromData(java.util.Map<String, Object> data) {
        CompoundTag tag = NativeItemMetadata.encode(data);
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalArgumentException("UNKNOWN_NESTED_NATIVE_ITEM: " + tag.getString("id"));
        return CraftItemStack.asCraftMirror(readNativeStack(tag));
    }

    /** Restores plugin-owned NBT through native validation and capability initialization. */
    public static ItemStack readNativeStack(CompoundTag tag) {
        Objects.requireNonNull(tag, "tag");
        ResourceLocation id = ResourceLocation.tryParse(tag.getString("id"));
        if (id == null) throw new IllegalArgumentException("UNKNOWN_NATIVE_ITEM: " + tag.getString("id"));
        requireItem(id);
        if (!tag.contains("Count", Tag.TAG_ANY_NUMERIC)) {
            throw new IllegalArgumentException("INVALID_NATIVE_ITEM_NBT: Count");
        }
        if (tag.contains("tag") && !tag.contains("tag", Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("INVALID_NATIVE_ITEM_NBT: tag");
        }
        NativeItemExtensions.validateSerialized(tag);
        return NativeItemDeserialization.read(tag);
    }
    @Override public boolean isCrossbowProjectile(org.bukkit.inventory.ItemStack stack) {
        var item = toNative(stack).getItem();
        return item instanceof net.minecraft.world.item.ArrowItem || item instanceof net.minecraft.world.item.FireworkRocketItem;
    }
    @Override public org.bukkit.FireworkEffect.Type fireworkType(java.util.Map<String, Object> data) {
        return NativeFireworkShapeProjection.type(NativeFireworkShapeData.read(NativeItemMetadata.encode(data)));
    }
    @Override public java.util.Map<String, Object> fireworkTypeData(org.bukkit.FireworkEffect.Type type) {
        var tag = new CompoundTag();
        NativeFireworkShapeData.write(NativeFireworkShapeProjection.shape(type), tag);
        return NativeItemMetadata.decode(tag);
    }
    @Override public org.bukkit.block.BlockState blockState(Material material, java.util.Map<String, Object> data) {
        if (material == Material.SHIELD) {
            Object base = data.get("Base");
            var color = base instanceof Number number ? org.bukkit.DyeColor.getByWoolData(number.byteValue()) : org.bukkit.DyeColor.WHITE;
            if (color == null) throw new IllegalArgumentException("Unknown shield base color: " + base);
            material = Material.valueOf(color.name() + "_BANNER");
        }
        var state = NativeBlockData.block(material).defaultBlockState();
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.EntityBlock provider)) throw new IllegalArgumentException("Material has no block entity: " + material);
        var entity = provider.newBlockEntity(net.minecraft.core.BlockPos.ZERO, state);
        if (entity == null) throw new IllegalStateException("Could not create block entity for " + material);
        CompoundTag original = NativeItemMetadata.encode(data);
        entity.load(original);
        if (entity instanceof NativeBlockEntityPersistentDataAccess access && data.containsKey("BukkitValues")) access.meldrite$loadPersistentData(NativeItemMetadata.encode(dev.meldrite.paper.facade.ItemNbtData.compound(data.get("BukkitValues"))));
        var result = org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockState.createUnplaced(state, entity);
        if (result instanceof org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockEntityState<?> craft) craft.preserveUnhandledItemData(original);
        return result;
    }
    @Override public java.util.Map<String, Object> blockStateData(Material material, org.bukkit.block.BlockState state) {
        if (material == Material.SHIELD && state instanceof org.bukkit.craftbukkit.v1_20_R1.block.CraftBanner banner) {
            var data = NativeItemMetadata.decode(banner.getSnapshotNBT());
            data.put("Base", (int) banner.getBaseColor().getWoolData());
            return data;
        }
        if (!(state instanceof org.bukkit.craftbukkit.v1_20_R1.block.CraftBlockEntityState<?> craft) || craft.getType() != material) throw new IllegalArgumentException("Block state does not match item material " + material);
        return NativeItemMetadata.decode(craft.getSnapshotNBT());
    }
    @Override public ItemFactoryAdapter.Presentation presentation(org.bukkit.inventory.ItemStack original) {
        ItemStack stack = CraftItemStack.asNMSCopy(original);
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return new ItemFactoryAdapter.Presentation(id.getNamespace(), id.getPath(), stack.getCount(),
                stack.getTag() == null ? null : stack.getTag().toString(), Component.Serializer.toJson(stack.getDisplayName()),
                Language.getInstance().getOrDefault(stack.getItem().getDescriptionId(stack)));
    }
    @Override public Material getSpawnEgg(EntityType type) {
        if (type == EntityType.UNKNOWN) return null;
        ResourceLocation key = new ResourceLocation(type.getKey().getNamespace(), type.getKey().getKey());
        var nativeType = BuiltInRegistries.ENTITY_TYPE.getOptional(key).orElseThrow(() -> new IllegalArgumentException("UNKNOWN_ENTITY_TYPE: " + key));
        SpawnEggItem egg = SpawnEggItem.byId(nativeType);
        if (egg == null) return null;
        Material result = material(egg);
        if (result == null) throw new UnsupportedOperationException("UNREPRESENTABLE_NATIVE_SPAWN_EGG: " + BuiltInRegistries.ITEM.getKey(egg));
        return result;
    }
    @Override public Material fromLegacy(Material material, short damage) {
        if (!material.isLegacy()) return material;
        if (material == Material.LEGACY_AIR) return Material.AIR;
        ItemStack stack = legacyStack(material, damage, 1, new CompoundTag());
        Material result = material(stack.getItem());
        if (result == null) throw new UnsupportedOperationException("UNREPRESENTABLE_LEGACY_MATERIAL: " + material + ":" + damage);
        return result;
    }

    private static ItemStack legacyStack(Material material, short damage, int count, CompoundTag metadata) {
        // CraftLegacy skips numeric spawn eggs: the vanilla fixer cannot read their old entity choice.
        if (material == Material.LEGACY_MONSTER_EGG) {
            EntityType type = damage == 0 ? EntityType.PIG : EntityType.fromId(damage & 0xff);
            if (type == null || type == EntityType.UNKNOWN) throw new IllegalArgumentException("UNKNOWN_LEGACY_SPAWN_EGG: " + damage);
            var key = type.getKey();
            var nativeType = BuiltInRegistries.ENTITY_TYPE.getOptional(new ResourceLocation(key.getNamespace(), key.getKey())).orElseThrow(() -> new IllegalArgumentException("UNKNOWN_LEGACY_ENTITY: " + type));
            SpawnEggItem egg = SpawnEggItem.byId(nativeType);
            if (egg == null) throw new IllegalArgumentException("LEGACY_ENTITY_HAS_NO_SPAWN_EGG: " + type);
            ItemStack result = new ItemStack(egg, count);
            if (!metadata.isEmpty()) result.setTag(metadata.copy());
            return result;
        }
        CompoundTag old = new CompoundTag();
        old.putInt("id", material.getId()); old.putShort("Damage", damage); old.putByte("Count", (byte) 1);
        old.put("tag", metadata.copy());
        CompoundTag updated = (CompoundTag) DataFixers.getDataFixer().update(References.ITEM_STACK,
                new Dynamic<Tag>(NbtOps.INSTANCE, old), -1, SharedConstants.getCurrentVersion().getDataVersion().getVersion()).getValue();
        ResourceLocation id = ResourceLocation.tryParse(updated.getString("id"));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id) || id.toString().equals("minecraft:air")) {
            if (!material.isBlock()) throw new IllegalArgumentException("UNMAPPABLE_LEGACY_ITEM: " + material + ":" + damage);
            var state = DataFixers.getDataFixer().update(References.BLOCK_STATE, BlockStateData.getTag(material.getId() << 4 | damage & 15),
                    100, SharedConstants.getCurrentVersion().getDataVersion().getVersion());
            id = ResourceLocation.tryParse(state.get("Name").asString(""));
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) throw new IllegalArgumentException("UNMAPPABLE_LEGACY_BLOCK: " + material + ":" + damage);
            Item item = BuiltInRegistries.BLOCK.get(id).asItem();
            if (item == net.minecraft.world.item.Items.AIR) throw new IllegalArgumentException("LEGACY_BLOCK_HAS_NO_ITEM: " + material);
            updated.putString("id", BuiltInRegistries.ITEM.getKey(item).toString());
        }
        ItemStack result = readNativeStack(updated);
        if (result.isEmpty()) throw new IllegalArgumentException("UNMAPPABLE_LEGACY_ITEM: " + material + ":" + damage);
        result.setCount(count);
        return result;
    }
    private static Item requireItem(ResourceLocation id) { return BuiltInRegistries.ITEM.getOptional(id).orElseThrow(() -> new IllegalArgumentException("UNKNOWN_NATIVE_ITEM: " + id)); }
    public static Item item(Material material) {
        var key = material.getKey();
        ResourceLocation id = new ResourceLocation(key.getNamespace(), key.getKey());
        return BuiltInRegistries.ITEM.getOptional(id).orElseGet(() -> BuiltInRegistries.BLOCK.getOptional(id)
                .orElseThrow(() -> new IllegalArgumentException("UNKNOWN_NATIVE_MATERIAL: " + id)).asItem());
    }
    public static Material material(Item item) {
        return NativeMaterialProjection.material(item);
    }

    static final class JavaRandom implements net.minecraft.util.RandomSource {
        private final java.util.Random random;
        JavaRandom(java.util.Random random) { this.random = Objects.requireNonNull(random); }
        @Override public net.minecraft.util.RandomSource fork() { throw new UnsupportedOperationException("Java Random cannot split"); }
        @Override public net.minecraft.world.level.levelgen.PositionalRandomFactory forkPositional() { throw new UnsupportedOperationException("Java Random cannot provide a splitter"); }
        @Override public void setSeed(long seed) { random.setSeed(seed); }
        @Override public int nextInt() { return random.nextInt(); }
        @Override public int nextInt(int bound) { return random.nextInt(bound); }
        @Override public long nextLong() { return random.nextLong(); }
        @Override public boolean nextBoolean() { return random.nextBoolean(); }
        @Override public float nextFloat() { return random.nextFloat(); }
        @Override public double nextDouble() { return random.nextDouble(); }
        @Override public double nextGaussian() { return random.nextGaussian(); }
    }
}
