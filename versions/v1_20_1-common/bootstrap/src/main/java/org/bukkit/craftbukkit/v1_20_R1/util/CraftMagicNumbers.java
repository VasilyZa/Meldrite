package org.bukkit.craftbukkit.v1_20_R1.util;

import com.google.common.collect.ImmutableMultimap;
import com.google.common.collect.Multimap;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Dynamic;
import dev.meldrite.v1201.compat.NativeChatMessage;
import dev.meldrite.v1201.compat.NativeLegacyConversion;
import dev.meldrite.v1201.compat.NativeMaterialProjection;
import dev.meldrite.v1201.compat.NativeEntityExtensions;
import dev.meldrite.v1201.hook.AbstractBlockPaperAccessMixin;
import dev.meldrite.v1201.hook.DefaultAttributePaperAccessMixin;
import dev.meldrite.v1201.hook.EntityIdPaperAccessMixin;
import dev.meldrite.v1201.hook.EntitySerializationPaperAccessMixin;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import net.kyori.adventure.text.flattener.ComponentFlattener;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.bukkit.Bukkit;
import org.bukkit.FeatureFlag;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.UnsafeValues;
import org.bukkit.attribute.Attributable;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.CommandSender;
import org.bukkit.craftbukkit.command.VanillaCommandWrapper;
import org.bukkit.craftbukkit.v1_20_R1.CraftFeatureFlag;
import org.bukkit.craftbukkit.v1_20_R1.CraftServer;
import org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity;
import org.bukkit.craftbukkit.v1_20_R1.inventory.CraftItemStack;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.material.MaterialData;
import org.bukkit.plugin.InvalidPluginException;
import org.bukkit.plugin.PluginDescriptionFile;

/** Craft's UnsafeValues ABI backed by Minecraft's registries, item NBT and data fixer. */
@SuppressWarnings({"deprecation", "removal"})
public final class CraftMagicNumbers implements UnsafeValues {
    public static final UnsafeValues INSTANCE = new CraftMagicNumbers();
    private static final Map<Block, Material> BLOCK_MATERIAL = NativeMaterialProjection.blockMaterialMap();
    private static final ComponentFlattener FLATTENER = ComponentFlattener.basic().toBuilder()
            .mapper(TranslatableComponent.class, component -> {
                net.minecraft.network.chat.Component nativeText = net.minecraft.network.chat.Component.Serializer.fromJson(GsonComponentSerializer.gson().serialize(component.children(List.of())));
                if (nativeText == null) throw new IllegalArgumentException("Invalid translatable component");
                return nativeText.getString();
            }).build();
    private CraftMagicNumbers() {}
    @Override public ComponentFlattener componentFlattener() { return FLATTENER; }
    @Override public PlainComponentSerializer plainComponentSerializer() { return PlainComponentSerializer.builder().flattener(FLATTENER).build(); }
    @Override public PlainTextComponentSerializer plainTextSerializer() { return PlainTextComponentSerializer.plainText(); }
    @Override public GsonComponentSerializer gsonComponentSerializer() { return GsonComponentSerializer.gson(); }
    @Override public GsonComponentSerializer colorDownsamplingGsonComponentSerializer() { return GsonComponentSerializer.colorDownsamplingGson(); }
    @Override public LegacyComponentSerializer legacyComponentSerializer() { return LegacyComponentSerializer.legacySection(); }

    public static ResourceLocation key(Material material) {
        var key = Objects.requireNonNull(material).getKey(); return new ResourceLocation(key.getNamespace(), key.getKey());
    }
    public static Item getItem(Material material) {
        if (material == null) return null;
        return material.isLegacy() ? NativeLegacyConversion.item(material, (short) 0) : NativeMaterialProjection.item(material);
    }
    public static Item getItem(Material material, short data) { return NativeLegacyConversion.item(Objects.requireNonNull(material), data); }
    public static Block getBlock(Material material) {
        if (material == null) return null;
        return material.isLegacy() ? NativeLegacyConversion.block(material, (byte) 0).getBlock() : NativeMaterialProjection.block(material);
    }
    public static BlockState getBlock(Material material, byte data) { return NativeLegacyConversion.block(Objects.requireNonNull(material), data); }
    public static BlockState getBlock(MaterialData material) { return getBlock(material.getItemType(), material.getData()); }
    public static Material getMaterial(Item item) { return NativeMaterialProjection.material(item); }
    public static Material getMaterial(Block block) { return NativeMaterialProjection.material(block); }
    public static MaterialData getMaterial(BlockState state) { return NativeLegacyConversion.toLegacyData(state); }
    public static MaterialData getMaterialData(Item item) { return NativeLegacyConversion.toLegacyData(getMaterial(item)); }
    public static byte toLegacyData(BlockState state) { return NativeLegacyConversion.toLegacyData(state).getData(); }
    public static net.minecraft.world.entity.EntityType<?> getEntityTypes(EntityType type) {
        if (type == null || type == EntityType.UNKNOWN) return null;
        return dev.meldrite.v1201.compat.NativeEntityTypeProjection.nativeType(type);
    }
    public static EntityType getEntityType(net.minecraft.world.entity.EntityType<?> type) {
        return type == null ? null : dev.meldrite.v1201.compat.NativeEntityTypeProjection.bukkit(type);
    }
    @Override public Material toLegacy(Material material) { return material == null || material.isLegacy() ? material : NativeLegacyConversion.toLegacyData(material).getItemType(); }
    @Override public Material fromLegacy(Material material) { return material == null || !material.isLegacy() ? material : fromLegacy(new MaterialData(material)); }
    @Override public Material fromLegacy(MaterialData material) { return fromLegacy(material, false); }
    @Override public Material fromLegacy(MaterialData material, boolean itemPriority) { return NativeLegacyConversion.fromLegacy(material, itemPriority); }
    @Override public org.bukkit.block.data.BlockData fromLegacy(Material material, byte data) {
        return org.bukkit.craftbukkit.v1_20_R1.block.data.CraftBlockData.fromData(NativeLegacyConversion.block(Objects.requireNonNull(material), data));
    }
    @Override public Material getMaterial(String material, int version) {
        Objects.requireNonNull(material, "material"); requireVersion(version);
        if (version == getDataVersion()) {
            Material direct = Material.getMaterial(material); return direct == null ? NativeMaterialProjection.match(material, false) : direct;
        }
        String id = material.indexOf(':') < 0 ? "minecraft:" + material.toLowerCase(Locale.ROOT) : material.toLowerCase(Locale.ROOT);
        var original = new Dynamic<Tag>(NbtOps.INSTANCE, StringTag.valueOf(id));
        var converted = DataFixers.getDataFixer().update(References.ITEM_NAME, original, version, getDataVersion());
        if (original.equals(converted)) converted = DataFixers.getDataFixer().update(References.BLOCK_NAME, original, version, getDataVersion());
        String updated = converted.asString("");
        Material projection = NativeMaterialProjection.match(updated, false); return projection == null ? Material.matchMaterial(updated) : projection;
    }
    @Override public int getDataVersion() { return SharedConstants.getCurrentVersion().getDataVersion().getVersion(); }
    public String getMappingsVersion() { return "yarn-1.20.1+build.10-v2"; }
    @Override public ItemStack modifyItemStack(ItemStack original, String arguments) {
        Objects.requireNonNull(original); Objects.requireNonNull(arguments);
        CompoundTag parsed;
        try { parsed = TagParser.parseTag(arguments); }
        catch (CommandSyntaxException failure) { throw new IllegalArgumentException("Could not parse ItemStack NBT", failure); }
        var stack = CraftItemStack.asNMSCopy(original);
        if (stack.isEmpty()) throw new IllegalArgumentException("Cannot apply NBT to an empty item");
        stack.setTag(parsed);
        var meta = CraftItemStack.getItemMeta(stack);
        if (!original.setItemMeta(meta)) throw new IllegalArgumentException("Item rejected its native metadata");
        return original;
    }
    @Override public byte[] serializeItem(ItemStack item) {
        var stack = CraftItemStack.asNMSCopy(Objects.requireNonNull(item, "item"));
        if (stack.isEmpty()) throw new IllegalArgumentException("air cannot be serialized");
        return serializeNbtToBytes(stack.save(new CompoundTag()));
    }
    @Override public ItemStack deserializeItem(byte[] data) {
        var encoded = deserializeNbtFromBytes(data);
        int version = encoded.getInt("DataVersion");
        var upgraded = (CompoundTag) DataFixers.getDataFixer().update(References.ITEM_STACK,
                new Dynamic<Tag>(NbtOps.INSTANCE, encoded), version, getDataVersion()).getValue();
        ResourceLocation id = ResourceLocation.tryParse(upgraded.getString("id"));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) throw new IllegalArgumentException("UNKNOWN_SERIALIZED_ITEM: " + upgraded.getString("id"));
        return CraftItemStack.asCraftMirror(dev.meldrite.v1201.compat.NativeItemBridge.readNativeStack(upgraded));
    }
    private byte[] serializeNbtToBytes(CompoundTag compound) {
        compound.putInt("DataVersion", getDataVersion());
        var output = new ByteArrayOutputStream();
        try { NbtIo.writeCompressed(compound, output); } catch (IOException failure) { throw new IllegalArgumentException("Could not encode native NBT", failure); }
        return output.toByteArray();
    }
    private CompoundTag deserializeNbtFromBytes(byte[] data) {
        Objects.requireNonNull(data, "data");
        if (data.length == 0) throw new IllegalArgumentException("cannot deserialize nothing");
        try { var result = NbtIo.readCompressed(new ByteArrayInputStream(data)); requireVersion(result.getInt("DataVersion")); return result; }
        catch (IOException failure) { throw new IllegalArgumentException("Could not decode native NBT", failure); }
    }
    private void requireVersion(int version) { if (version > getDataVersion()) throw new IllegalArgumentException("Newer version! Server downgrades are not supported!"); }
    @Override public String getBlockTranslationKey(Material material) { Block block = getBlock(material); return block == null ? null : block.getDescriptionId(); }
    @Override public String getItemTranslationKey(Material material) { Item item = getItem(material); return item == null ? null : item.getDescriptionId(); }
    @Override public String getTranslationKey(EntityType type) {
        var handle = getEntityTypes(Objects.requireNonNull(type));
        if (handle == null) throw new IllegalArgumentException("Invalid EntityType: " + type); return handle.getDescriptionId();
    }
    @Override public String getTranslationKey(ItemStack item) { return CraftItemStack.asNMSCopy(Objects.requireNonNull(item)).getDescriptionId(); }
    @Override public io.papermc.paper.inventory.ItemRarity getItemRarity(Material material) {
        Item item = requireItem(material);
        return dev.meldrite.v1201.compat.NativeItemRarityProjection.rarity(item.getRarity(item.getDefaultInstance()));
    }
    @Override public io.papermc.paper.inventory.ItemRarity getItemStackRarity(ItemStack item) {
        return dev.meldrite.v1201.compat.NativeItemRarityProjection.rarity(CraftItemStack.asNMSCopy(Objects.requireNonNull(item)).getRarity());
    }
    @Override public boolean isValidRepairItemStack(ItemStack repaired, ItemStack material) {
        var item = CraftItemStack.asNMSCopy(Objects.requireNonNull(repaired)); return item.getItem().isValidRepairItem(item, CraftItemStack.asNMSCopy(Objects.requireNonNull(material)));
    }
    @Override public Multimap<Attribute, AttributeModifier> getDefaultAttributeModifiers(Material material, EquipmentSlot slot) {
        var attributes = ImmutableMultimap.<Attribute, AttributeModifier>builder();
        requireItem(material).getDefaultAttributeModifiers(nativeSlot(slot)).forEach((nativeAttribute, modifier) -> {
            ResourceLocation key = BuiltInRegistries.ATTRIBUTE.getKey(nativeAttribute);
            Attribute attribute = org.bukkit.Registry.ATTRIBUTE.get(namespaced(key));
            if (attribute == null) throw new UnsupportedOperationException("UNREPRESENTABLE_NATIVE_ATTRIBUTE: " + key);
            attributes.put(attribute, new AttributeModifier(modifier.getId(), modifier.getName(), modifier.getAmount(), AttributeModifier.Operation.values()[modifier.getOperation().ordinal()], slot));
        });
        return attributes.build();
    }
    @Override public Multimap<Attribute, AttributeModifier> getItemAttributes(Material material, EquipmentSlot slot) { return getDefaultAttributeModifiers(material, slot); }
    @Override public FeatureFlag getFeatureFlag(NamespacedKey key) { return CraftFeatureFlag.getFromNMS(Objects.requireNonNull(key)); }
    @Override public boolean isCollidable(Material material) {
        Block block = getBlock(Objects.requireNonNull(material));
        if (block == null) throw new IllegalArgumentException(material + " is not a block"); return ((AbstractBlockPaperAccessMixin) block).meldrite$isCollidable();
    }
    @Override public boolean isSupportedApiVersion(String version) { return dev.meldrite.paper.DescriptorAdapter.isSupportedApiVersion(version); }
    @Override public void checkSupported(PluginDescriptionFile description) throws InvalidPluginException {
        Objects.requireNonNull(description);
        if (description.getAPIVersion() != null && !isSupportedApiVersion(description.getAPIVersion())) throw new InvalidPluginException("Unsupported API version " + description.getAPIVersion());
    }
    public static boolean isLegacy(PluginDescriptionFile description) { return Objects.requireNonNull(description).getAPIVersion() == null; }
    @Override public int getProtocolVersion() { return SharedConstants.getProtocolVersion(); }
    @Override public String getMainLevelName() { return ((CraftServer) Bukkit.getServer()).getServer().getProperties().levelName; }
    @Override public boolean hasDefaultEntityAttributes(NamespacedKey key) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(identifier(Objects.requireNonNull(key))).orElse(null); return type != null && DefaultAttributes.hasSupplier(type);
    }
    @Override public Attributable getDefaultEntityAttributes(NamespacedKey key) {
        var type = BuiltInRegistries.ENTITY_TYPE.getOptional(identifier(Objects.requireNonNull(key))).orElseThrow(() -> new IllegalArgumentException("Unknown EntityType: " + key));
        if (!DefaultAttributes.hasSupplier(type)) throw new IllegalArgumentException("EntityType has no default attributes: " + key);
        @SuppressWarnings("unchecked") var livingType = (net.minecraft.world.entity.EntityType<? extends net.minecraft.world.entity.LivingEntity>) type;
        AttributeSupplier container = DefaultAttributes.getSupplier(livingType);
        return new Attributable() {
            @Override public AttributeInstance getAttribute(Attribute attribute) {
                var nativeAttribute = BuiltInRegistries.ATTRIBUTE.getOptional(identifier(Objects.requireNonNull(attribute).getKey())).orElse(null);
                if (nativeAttribute == null || !container.hasAttribute(nativeAttribute)) return null;
                return new ReadOnlyAttribute(attribute, nativeAttribute, container);
            }
            @Override public void registerAttribute(Attribute attribute) { throw new UnsupportedOperationException("Default entity attributes are immutable"); }
        };
    }
    private record ReadOnlyAttribute(Attribute attribute, net.minecraft.world.entity.ai.attributes.Attribute nativeAttribute, AttributeSupplier container) implements AttributeInstance {
        @Override public Attribute getAttribute() { return attribute; }
        @Override public double getBaseValue() { return container.getBaseValue(nativeAttribute); }
        @Override public double getValue() { return container.getValue(nativeAttribute); }
        @Override public double getDefaultValue() { return nativeAttribute.getDefaultValue(); }
        @Override public java.util.Collection<AttributeModifier> getModifiers() {
            return ((DefaultAttributePaperAccessMixin) container).meldrite$getInstances().get(nativeAttribute).getModifiers().stream()
                    .map(modifier -> new AttributeModifier(modifier.getId(), modifier.getName(), modifier.getAmount(), AttributeModifier.Operation.values()[modifier.getOperation().ordinal()])).toList();
        }
        @Override public void setBaseValue(double value) { throw new UnsupportedOperationException("Default entity attributes are immutable"); }
        @Override public void addModifier(AttributeModifier modifier) { throw new UnsupportedOperationException("Default entity attributes are immutable"); }
        @Override public void addTransientModifier(AttributeModifier modifier) { throw new UnsupportedOperationException("Default entity attributes are immutable"); }
        @Override public void removeModifier(AttributeModifier modifier) { throw new UnsupportedOperationException("Default entity attributes are immutable"); }
    }
    private static Item requireItem(Material material) { Item item = getItem(Objects.requireNonNull(material)); if (item == null) throw new IllegalArgumentException(material + " is not an item"); return item; }
    private static ResourceLocation identifier(NamespacedKey key) { return new ResourceLocation(key.getNamespace(), key.getKey()); }
    private static NamespacedKey namespaced(ResourceLocation key) { return new NamespacedKey(key.getNamespace(), key.getPath()); }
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
    private static UnsupportedOperationException unsupported(String method) { return new UnsupportedOperationException("UNSUPPORTED_NATIVE_UNSAFE_VALUES: " + method); }
    @Override public Component resolveWithContext(Component component, CommandSender context,
            org.bukkit.entity.Entity subject, boolean bypass) throws IOException {
        Objects.requireNonNull(component, "component");
        if (!(Bukkit.getServer() instanceof CraftServer craft)) throw new IllegalStateException("Bukkit server is not a native CraftServer");
        var server = craft.getServer();
        if (server.isSameThread()) return resolveComponent(component, context, subject, bypass);

        // Acquire native handles and query Bukkit permissions only after reaching the server thread.
        var resolution = new FutureTask<Component>(() -> {
            if (!server.isSameThread() || server.isStopped()) {
                throw new RejectedExecutionException("Server primary execution is unavailable during component resolution");
            }
            return resolveComponent(component, context, subject, bypass);
        });
        server.executeIfPossible(resolution);
        while (true) {
            try {
                return resolution.get(100, TimeUnit.MILLISECONDS);
            } catch (TimeoutException pending) {
                // An accepted native task may remain queued when the server stops ticking.
                if ((server.isStopped() || !server.isRunning() || !server.getRunningThread().isAlive())
                        && resolution.cancel(false)) {
                    throw new IOException("Server stopped before component resolution completed");
                }
            } catch (InterruptedException failure) {
                resolution.cancel(false);
                Thread.currentThread().interrupt();
                throw new IOException("Interrupted while waiting for component resolution", failure);
            } catch (ExecutionException failure) {
                Throwable cause = failure.getCause();
                if (cause instanceof IOException io) throw io;
                if (cause instanceof RuntimeException runtime) throw runtime;
                if (cause instanceof Error error) throw error;
                throw new IOException("Could not resolve component with context", cause);
            }
        }
    }

    private static Component resolveComponent(Component component, CommandSender context,
            org.bukkit.entity.Entity subject, boolean bypass) throws IOException {
        CommandSourceStack source = context == null ? null : VanillaCommandWrapper.getListener(context);
        if (source != null) {
            // Vanilla checks level 2 for selectors. Keep the permission change local to this resolution.
            boolean selectorsAllowed = bypass || context.hasPermission("minecraft.command.selector");
            source = selectorsAllowed ? source.withMaximumPermission(2) : source.withPermission(0);
        }
        if (subject != null && !(subject instanceof CraftEntity)) throw new IllegalArgumentException("Only native CraftEntities can be scoreboard subjects");
        var nativeSubject = subject == null ? null : ((CraftEntity) subject).getHandle();
        try {
            return NativeChatMessage.component(ComponentUtils.updateForEntity(source,
                    NativeChatMessage.text(component), nativeSubject, 0));
        } catch (CommandSyntaxException failure) {
            throw new IOException("Could not resolve component with context", failure);
        }
    }
    @Override public void reportTimings() { throw unsupported("reportTimings"); }
    @Override public String getTimingsServerName() { throw unsupported("getTimingsServerName"); }
    @Override public com.destroystokyo.paper.util.VersionFetcher getVersionFetcher() {
        return new com.destroystokyo.paper.util.VersionFetcher.DummyVersionFetcher();
    }
    @Override public byte[] processClass(PluginDescriptionFile description, String path, byte[] bytes) {
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(bytes, "bytes");
        try {
            return org.bukkit.craftbukkit.util.Commodore.convert(bytes, !isLegacy(description));
        } catch (RuntimeException failure) {
            Bukkit.getLogger().log(java.util.logging.Level.SEVERE,
                    "Fatal error converting " + description.getFullName() + ":" + path, failure);
            return bytes;
        }
    }
    @Override public org.bukkit.advancement.Advancement loadAdvancement(NamespacedKey key, String json) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(json, "json");
        if (!(Bukkit.getServer() instanceof CraftServer craft)) throw new IllegalStateException("Bukkit server is not a native CraftServer");
        var id = identifier(key);
        var loader = craft.getServer().getAdvancements();
        var manager = ((dev.meldrite.v1201.hook.ServerAdvancementLoaderAccessMixin) (Object) loader).meldrite$getManager();
        if (manager.get(id) != null) throw new IllegalArgumentException("Advancement already exists: " + key);
        final com.google.gson.JsonObject document;
        try {
            document = com.google.gson.JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException failure) {
            throw new IllegalArgumentException("Invalid advancement JSON: " + key, failure);
        }
        var builder = net.minecraft.advancements.Advancement.Builder.fromJson(document,
                new net.minecraft.advancements.critereon.DeserializationContext(id, craft.getServer().getLootData()));
        if (builder == null) throw new IllegalArgumentException("Advancement JSON produced no builder: " + key);
        if (!builder.canBuild(manager::get)) throw new IllegalArgumentException("Unknown advancement parent for " + key);
        manager.add(java.util.Map.of(id, builder));
        var loaded = manager.get(id);
        if (loaded == null) throw new IllegalStateException("Native advancement manager rejected " + key);
        return new org.bukkit.craftbukkit.v1_20_R1.advancement.CraftAdvancement(loaded);
    }
    @Override public boolean removeAdvancement(NamespacedKey key) {
        Objects.requireNonNull(key, "key");
        if (!(Bukkit.getServer() instanceof CraftServer craft)) throw new IllegalStateException("Bukkit server is not a native CraftServer");
        var manager = ((dev.meldrite.v1201.hook.ServerAdvancementLoaderAccessMixin) (Object) craft.getServer().getAdvancements()).meldrite$getManager();
        var id = identifier(key);
        if (manager.get(id) == null) return false;
        manager.remove(java.util.Set.of(id));
        return manager.get(id) == null;
    }
    @Override public org.bukkit.inventory.CreativeCategory getCreativeCategory(Material material) {
        Objects.requireNonNull(material, "material");
        if (!(Bukkit.getServer() instanceof CraftServer craft)) throw new IllegalStateException("Bukkit server is not a native CraftServer");
        return NativeMaterialProjection.creativeCategory(material, craft.getServer().registryAccess());
    }
    @Override public byte[] serializeEntity(org.bukkit.entity.Entity entity) {
        Objects.requireNonNull(entity, "entity");
        if (!(entity instanceof org.bukkit.craftbukkit.v1_20_R1.entity.CraftEntity craft)) throw new IllegalArgumentException("Only native CraftEntities can be serialized");
        var handle = craft.getHandle();
        if (!(handle.level() instanceof net.minecraft.server.level.ServerLevel nativeWorld) || !nativeWorld.getServer().isSameThread()) throw new IllegalStateException("ASYNC_ENTITY_SERIALIZATION");
        var accessor = (EntitySerializationPaperAccessMixin) handle;
        var passengers = accessor.meldrite$getPassengerList();
        var compound = new CompoundTag();
        accessor.meldrite$setPassengerList(com.google.common.collect.ImmutableList.of());
        try {
            if (!handle.save(compound)) throw new IllegalArgumentException("Entity cannot be serialized: " + BuiltInRegistries.ENTITY_TYPE.getKey(handle.getType()));
        } finally { accessor.meldrite$setPassengerList(passengers); }
        return serializeNbtToBytes(compound);
    }
    @Override public org.bukkit.entity.Entity deserializeEntity(byte[] data, org.bukkit.World world) { return deserializeEntity(data, world, false); }
    @Override public org.bukkit.entity.Entity deserializeEntity(byte[] data, org.bukkit.World world, boolean preserveUUID) {
        var compound = deserializeNbtFromBytes(data);
        Objects.requireNonNull(world, "world");
        if (!(world instanceof org.bukkit.craftbukkit.v1_20_R1.CraftWorld craft)) throw new IllegalArgumentException("Only native CraftWorlds can restore entities");
        var nativeWorld = craft.getHandle();
        if (!nativeWorld.getServer().isSameThread()) throw new IllegalStateException("ASYNC_ENTITY_DESERIALIZATION");
        compound = upgradeEntityNbt(compound, preserveUUID);
        ResourceLocation id = ResourceLocation.tryParse(compound.getString("id"));
        var type = id == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null);
        if (type == null || !type.canSerialize()) throw new IllegalArgumentException("UNRESTORABLE_SERIALIZED_ENTITY: " + compound.getString("id"));
        var handle = net.minecraft.world.entity.EntityType.create(compound, nativeWorld)
                .orElseThrow(() -> new IllegalArgumentException("The native entity could not be restored: " + id));
        return NativeEntityExtensions.bukkit(handle);
    }
    private CompoundTag upgradeEntityNbt(CompoundTag compound, boolean preserveUUID) {
        var upgraded = (CompoundTag) DataFixers.getDataFixer().update(References.ENTITY,
                new Dynamic<Tag>(NbtOps.INSTANCE, compound), compound.getInt("DataVersion"), getDataVersion()).getValue();
        if (!preserveUUID) upgraded.remove("UUID");
        return upgraded;
    }
    @Override public int nextEntityId() { return EntityIdPaperAccessMixin.meldrite$getCurrentId().incrementAndGet(); }
    @Override public NamespacedKey getBiomeKey(org.bukkit.RegionAccessor region, int x, int y, int z) {
        Objects.requireNonNull(region, "region");
        org.bukkit.block.Biome biome = region.getBiome(x, y, z);
        return biome == null ? null : biome.getKey();
    }
    @Override public void setBiomeKey(org.bukkit.RegionAccessor region, int x, int y, int z, NamespacedKey key) {
        Objects.requireNonNull(region, "region");
        Objects.requireNonNull(key, "key");
        org.bukkit.block.Biome biome = org.bukkit.Registry.BIOME.get(key);
        if (biome == null) throw new IllegalArgumentException("Unknown biome: " + key);
        region.setBiome(x, y, z, biome);
    }
    @Override public String getStatisticCriteriaKey(org.bukkit.Statistic statistic) {
        Objects.requireNonNull(statistic, "statistic");
        if (statistic.getType() != org.bukkit.Statistic.Type.UNTYPED) return "minecraft.custom:minecraft." + statistic.getKey().getKey();
        return org.bukkit.craftbukkit.v1_20_R1.CraftStatistic.getNMSStatistic(statistic).getName();
    }
    public static final class NBT {
        public static final int TAG_END = Tag.TAG_END;
        public static final int TAG_BYTE = Tag.TAG_BYTE;
        public static final int TAG_SHORT = Tag.TAG_SHORT;
        public static final int TAG_INT = Tag.TAG_INT;
        public static final int TAG_LONG = Tag.TAG_LONG;
        public static final int TAG_FLOAT = Tag.TAG_FLOAT;
        public static final int TAG_DOUBLE = Tag.TAG_DOUBLE;
        public static final int TAG_BYTE_ARRAY = Tag.TAG_BYTE_ARRAY;
        public static final int TAG_STRING = Tag.TAG_STRING;
        public static final int TAG_LIST = Tag.TAG_LIST;
        public static final int TAG_COMPOUND = Tag.TAG_COMPOUND;
        public static final int TAG_INT_ARRAY = Tag.TAG_INT_ARRAY;
        public static final int TAG_LONG_ARRAY = Tag.TAG_LONG_ARRAY;
        public static final int TAG_ANY_NUMBER = Tag.TAG_ANY_NUMERIC;
        private NBT() {}
    }
}
