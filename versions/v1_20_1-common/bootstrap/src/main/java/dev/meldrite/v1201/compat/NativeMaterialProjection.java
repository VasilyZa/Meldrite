package dev.meldrite.v1201.compat;

import com.google.common.collect.ImmutableMultimap;
import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.RecordItem;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.FireBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.CreativeCategory;

/** Exact enum and identity projection of the frozen native item and block registries. */
public final class NativeMaterialProjection {
    private record Entry(ResourceLocation key, Item item, Block block, boolean extended, boolean interactable) { }
    private record State(Map<Material, Entry> entries, Map<ResourceLocation, Material> keys,
                         Map<Item, Material> items, Map<Block, Material> blocks) { }
    private static volatile State state;
    private static final MutableBlockMaterialMap BLOCK_MATERIAL = new MutableBlockMaterialMap();

    private NativeMaterialProjection() { }

    /** Stable Paper-facing conversion map; obtaining the reference does not bind Material. */
    public static Map<Block, Material> blockMaterialMap() { return BLOCK_MATERIAL; }

    public static synchronized void bind() {
        if (state != null) {
            if (state.items.size() != BuiltInRegistries.ITEM.size() || state.blocks.size() != BuiltInRegistries.BLOCK.size())
                throw new IllegalStateException("Native material registries changed after Material publication");
            for (Item item : BuiltInRegistries.ITEM) {
                Material material = state.items.get(item);
                if (material == null || !state.entries.get(material).key.equals(BuiltInRegistries.ITEM.getKey(item)))
                    throw new IllegalStateException("Native item identity changed after Material publication");
            }
            for (Block block : BuiltInRegistries.BLOCK) {
                Material material = state.blocks.get(block);
                if (material == null || !state.entries.get(material).key.equals(BuiltInRegistries.BLOCK.getKey(block)))
                    throw new IllegalStateException("Native block identity changed after Material publication");
            }
            return;
        }
        try {
            Material.class.getDeclaredMethod("meldrite$nativeMaterials");
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("Paper Material was loaded without the native Material API transform", failure);
        }
        var existing = new HashMap<ResourceLocation, Material>();
        var names = new HashSet<String>();
        for (Material material : Material.values()) {
            names.add(material.name());
            if (!material.isLegacy()) existing.put(identifier(material.getKey()), material);
        }
        var keys = new TreeSet<ResourceLocation>();
        keys.addAll(BuiltInRegistries.ITEM.keySet());
        keys.addAll(BuiltInRegistries.BLOCK.keySet());
        var entries = new IdentityHashMap<Material, Entry>();
        var itemMaterials = new IdentityHashMap<Item, Material>();
        var blockMaterials = new IdentityHashMap<Block, Material>();
        var materials = new HashMap<ResourceLocation, Material>();
        var additions = new ArrayList<Material>();
        var interactions = new HashMap<Class<?>, Boolean>();
        String interactionMethod = interactionMethod();
        int ordinal = Material.values().length;
        for (ResourceLocation key : keys) {
            Item item = BuiltInRegistries.ITEM.getOptional(key).orElse(null);
            Block block = BuiltInRegistries.BLOCK.getOptional(key).orElse(null);
            Material material = existing.get(key);
            boolean extended = material == null;
            if (extended) {
                String name = NativeEnumExtension.enumName(key.toString());
                if (!names.add(name)) throw new IllegalStateException("Native Material enum name collision: " + key);
                material = MaterialEnumExtension.create(name, ordinal++, item == null ? -1 : BuiltInRegistries.ITEM.getId(item),
                        item == null ? 0 : item.getMaxStackSize(), item == null ? 0 : item.getMaxDamage(),
                        new NamespacedKey(key.getNamespace(), key.getPath()), block != null);
                additions.add(material);
            }
            boolean interactable = extended && block != null && interactions.computeIfAbsent(block.getClass(),
                    type -> overridesInteraction(type, interactionMethod));
            entries.put(material, new Entry(key, item, block, extended, interactable));
            materials.put(key, material);
            if (item != null) itemMaterials.put(item, material);
            if (block != null) blockMaterials.put(block, material);
        }
        MaterialEnumExtension.publish(additions);
        State published = new State(Collections.unmodifiableMap(entries), Map.copyOf(materials),
                Collections.unmodifiableMap(itemMaterials), Collections.unmodifiableMap(blockMaterials));
        BLOCK_MATERIAL.bind(blockMaterials);
        state = published;
    }

    public static boolean extended(Material material) {
        State current = state;
        Entry entry = current == null ? null : current.entries.get(material);
        return entry != null && entry.extended;
    }

    public static Material material(Item item) {
        State current = state;
        if (current != null) return current.items.get(item);
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return key.getNamespace().equals("minecraft") ? Material.matchMaterial(key.toString()) : null;
    }

    public static Material material(Block block) {
        State current = state;
        if (current != null) return BLOCK_MATERIAL.get(block);
        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(block);
        return key.getNamespace().equals("minecraft") ? Material.matchMaterial(key.toString()) : null;
    }

    private static final class MutableBlockMaterialMap extends AbstractMap<Block, Material> {
        private volatile Map<Block, Material> backing;

        private void bind(Map<Block, Material> canonical) {
            if (backing != null) throw new IllegalStateException("Native block material map was already bound");
            backing = Collections.synchronizedMap(new IdentityHashMap<>(canonical));
        }

        private Map<Block, Material> backing() {
            State published = state;
            Map<Block, Material> current = backing;
            if (published == null || current == null) {
                throw new IllegalStateException("NATIVE_BLOCK_MATERIAL_MAP_NOT_BOUND: NativeMaterialProjection.bind() has not completed");
            }
            return current;
        }

        @Override public Set<Map.Entry<Block, Material>> entrySet() {
            Set<Map.Entry<Block, Material>> entries = backing().entrySet();
            // IdentityHashMap's own spliterator returns immutable snapshots.
            // An iterator-backed view keeps Paper's entries writable through streams as well.
            return new AbstractSet<>() {
                @Override public Iterator<Map.Entry<Block, Material>> iterator() { return entries.iterator(); }
                @Override public int size() { return entries.size(); }
                @Override public boolean contains(Object entry) { return entries.contains(entry); }
                @Override public boolean remove(Object entry) { return entries.remove(entry); }
                @Override public void clear() { entries.clear(); }
            };
        }
        @Override public Material get(Object key) { return backing().get(key); }
        @Override public boolean containsKey(Object key) { return backing().containsKey(key); }
        @Override public Material put(Block key, Material value) { return backing().put(key, value); }
        @Override public Material remove(Object key) { return backing().remove(key); }
        @Override public void clear() { backing().clear(); }
        @Override public int size() { return backing().size(); }
    }

    /** Resolves the item's actual native tab through the shared registry projection. */
    public static CreativeCategory creativeCategory(Material material, RegistryAccess registryManager) {
        Objects.requireNonNull(material, "material");
        return NativeCreativeCategoryProjection.category(requireItem(entry(material)), registryManager);
    }

    public static Item item(Material material) { return entry(material).item; }
    public static Block block(Material material) { return entry(material).block; }

    public static Material match(String text, boolean legacy) {
        State current = state;
        if (current == null || legacy || text == null) return null;
        ResourceLocation key = ResourceLocation.tryParse(text.toLowerCase(Locale.ROOT));
        return key == null ? null : current.keys.get(key);
    }

    /** Called by the Material transform only for appended constants. */
    public static Object property(Material material, String method, Object argument) {
        Entry entry = entry(material);
        Block block = entry.block;
        Item item = entry.item;
        var blockState = block == null ? null : block.defaultBlockState();
        return switch (method) {
            case "isBlock" -> block != null;
            case "isItem" -> item != null;
            case "isAir", "isEmpty" -> blockState != null && blockState.isAir();
            case "isEdible" -> item != null && item.isEdible();
            case "isRecord" -> item instanceof RecordItem;
            case "isSolid" -> blockState != null && blockState.isSolid();
            case "isTransparent" -> blockState != null && blockState.propagatesSkylightDown(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            case "isOccluding" -> blockState != null && blockState.canOcclude();
            case "hasGravity" -> block instanceof FallingBlock;
            case "isFlammable" -> block != null && ((FireBlock) Blocks.FIRE).igniteOdds.getInt(block) > 0;
            case "isBurnable" -> block != null && ((FireBlock) Blocks.FIRE).burnOdds.getInt(block) > 0;
            case "isFuel" -> item != null && AbstractFurnaceBlockEntity.isFuel(item.getDefaultInstance());
            case "isCollidable" -> requireBlock(entry).hasCollision;
            case "getHardness" -> requireBlock(entry).defaultDestroyTime();
            case "getBlastResistance" -> requireBlock(entry).getExplosionResistance();
            case "getSlipperiness" -> requireBlock(entry).getFriction();
            case "getCraftingRemainingItem" -> material(requireItem(entry).getCraftingRemainingItem());
            case "getEquipmentSlot" -> equipmentSlot(LivingEntity.getEquipmentSlotForItem(requireItem(entry).getDefaultInstance()));
            case "getItemRarity" -> NativeItemRarityProjection.rarity(requireItem(entry).getRarity(requireItem(entry).getDefaultInstance()));
            case "getItemAttributes", "getDefaultAttributeModifiers" -> attributes(entry, (EquipmentSlot) argument);
            case "translationKey", "getTranslationKey" -> item != null ? item.getDescriptionId() : requireBlock(entry).getDescriptionId();
            case "getItemTranslationKey" -> item == null ? null : item.getDescriptionId();
            case "getBlockTranslationKey" -> block == null ? null : block.getDescriptionId();
            case "isEnabledByFeature" -> enabled(entry, (org.bukkit.World) argument);
            case "isInteractable" -> entry.interactable;
            case "getCreativeCategory" -> creativeCategory(material, liveRegistryManager());
            default -> throw new IllegalArgumentException("Unknown native Material property: " + method);
        };
    }

    private static Entry entry(Material material) {
        State current = state;
        Entry entry = current == null ? null : current.entries.get(material);
        if (entry == null) throw new IllegalArgumentException("Material has no native registry identity: " + material);
        return entry;
    }

    private static Class<?>[] interactionParameters() {
        return new Class<?>[]{BlockState.class, Level.class, BlockPos.class, Player.class,
                InteractionHand.class, BlockHitResult.class};
    }

    private static String interactionMethod() {
        Class<?>[] parameters = interactionParameters();
        // Match the native signature once so Mojmap, SRG and intermediary use the same binding.
        for (var method : BlockBehaviour.class.getDeclaredMethods()) {
            if (java.lang.reflect.Modifier.isPublic(method.getModifiers())
                    && method.getReturnType() == InteractionResult.class
                    && Arrays.equals(method.getParameterTypes(), parameters)) return method.getName();
        }
        throw new IllegalStateException("NATIVE_BLOCK_INTERACTION_METHOD_MISSING");
    }

    private static boolean overridesInteraction(Class<?> type, String method) {
        try {
            return type.getMethod(method, interactionParameters()).getDeclaringClass() != BlockBehaviour.class;
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("NATIVE_BLOCK_INTERACTION_BINDING_FAILED: " + type.getName(), failure);
        }
    }

    private static RegistryAccess liveRegistryManager() {
        if (!(org.bukkit.Bukkit.getServer() instanceof org.bukkit.craftbukkit.v1_20_R1.CraftServer craft)) {
            throw new IllegalStateException("Bukkit server is not a native CraftServer");
        }
        return craft.getServer().registryAccess();
    }
    private static Item requireItem(Entry entry) {
        if (entry.item == null) throw new IllegalArgumentException(entry.key + " is not an item");
        return entry.item;
    }
    private static Block requireBlock(Entry entry) {
        if (entry.block == null) throw new IllegalArgumentException(entry.key + " is not a block");
        return entry.block;
    }
    private static ResourceLocation identifier(NamespacedKey key) { return new ResourceLocation(key.getNamespace(), key.getKey()); }
    private static EquipmentSlot equipmentSlot(net.minecraft.world.entity.EquipmentSlot slot) {
        return switch (slot) {
            case MAINHAND -> EquipmentSlot.HAND;
            case OFFHAND -> EquipmentSlot.OFF_HAND;
            case FEET -> EquipmentSlot.FEET;
            case LEGS -> EquipmentSlot.LEGS;
            case CHEST -> EquipmentSlot.CHEST;
            case HEAD -> EquipmentSlot.HEAD;
        };
    }
    private static net.minecraft.world.entity.EquipmentSlot nativeSlot(EquipmentSlot slot) {
        return switch (Objects.requireNonNull(slot)) {
            case HAND -> net.minecraft.world.entity.EquipmentSlot.MAINHAND;
            case OFF_HAND -> net.minecraft.world.entity.EquipmentSlot.OFFHAND;
            case FEET -> net.minecraft.world.entity.EquipmentSlot.FEET;
            case LEGS -> net.minecraft.world.entity.EquipmentSlot.LEGS;
            case CHEST -> net.minecraft.world.entity.EquipmentSlot.CHEST;
            case HEAD -> net.minecraft.world.entity.EquipmentSlot.HEAD;
        };
    }
    private static Object attributes(Entry entry, EquipmentSlot slot) {
        var result = ImmutableMultimap.<Attribute, AttributeModifier>builder();
        requireItem(entry).getDefaultAttributeModifiers(nativeSlot(slot)).forEach((nativeAttribute, modifier) -> {
            ResourceLocation key = BuiltInRegistries.ATTRIBUTE.getKey(nativeAttribute);
            Attribute attribute = org.bukkit.Registry.ATTRIBUTE.get(new NamespacedKey(key.getNamespace(), key.getPath()));
            if (attribute == null) throw new UnsupportedOperationException("UNREPRESENTABLE_NATIVE_ATTRIBUTE: " + key);
            var operation = switch (modifier.getOperation()) {
                case ADDITION -> AttributeModifier.Operation.ADD_NUMBER;
                case MULTIPLY_BASE -> AttributeModifier.Operation.ADD_SCALAR;
                case MULTIPLY_TOTAL -> AttributeModifier.Operation.MULTIPLY_SCALAR_1;
            };
            result.put(attribute, new AttributeModifier(modifier.getId(), modifier.getName(), modifier.getAmount(), operation, slot));
        });
        return result.build();
    }
    private static boolean enabled(Entry entry, org.bukkit.World world) {
        Objects.requireNonNull(world, "world");
        if (!(world instanceof org.bukkit.craftbukkit.v1_20_R1.CraftWorld nativeWorld))
            throw new IllegalArgumentException("World has no native feature set: " + world);
        var features = nativeWorld.getHandle().enabledFeatures();
        return entry.item != null ? entry.item.isEnabled(features) : requireBlock(entry).isEnabled(features);
    }
}
