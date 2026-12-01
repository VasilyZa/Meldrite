package dev.meldrite.v1201.compat;

import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Forge Capability payloads are serialized outside the vanilla item tag. */
public final class NativeItemExtensions {
    private NativeItemExtensions() { }

    public static net.kyori.adventure.text.format.TextColor rarityColor(net.minecraft.world.item.Rarity rarity) {
        var style = java.util.Objects.requireNonNull(rarity.getStyleModifier().apply(net.minecraft.network.chat.Style.EMPTY),
                "Native item rarity style operator returned null for " + rarity.name());
        var color = style.getColor();
        if (color == null) throw new UnsupportedOperationException("NATIVE_ITEM_RARITY_HAS_NO_COLOR: " + rarity.name());
        return net.kyori.adventure.text.format.TextColor.color(color.getValue());
    }

    public interface Access {
        Item meldrite$currentItem();
        CompoundTag meldrite$saveCapabilities();
        void meldrite$loadCapabilities(CompoundTag capabilities);
        void meldrite$changeItem(net.minecraft.world.item.Item item);
        void meldrite$applyItemMeta(Item item, CompoundTag tag, CompoundTag capabilities);
    }

    /** Uses Forge's live registry delegate independently of stack count. */
    public static Item item(ItemStack stack) {
        return ((Access) (Object) stack).meldrite$currentItem();
    }

    public static float xpRepairRatio(ItemStack stack) { return stack.getXpRepairRatio(); }

    public static Map<String, Object> read(ItemStack stack) {
        CompoundTag capabilities = ((Access) (Object) stack).meldrite$saveCapabilities();
        return capabilities == null || capabilities.isEmpty() ? Map.of()
                : Map.of("ForgeCaps", NativeItemMetadata.decode(capabilities));
    }

    public static void validateSerialized(CompoundTag tag) {
        if (tag.contains("ForgeCaps") && !tag.contains("ForgeCaps", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("INVALID_FORGE_ITEM_CAPABILITIES");
        }
    }

    public static void apply(ItemStack stack, Map<String, Object> extensions) {
        CompoundTag data = capabilities(extensions);
        if (data != null) ((Access) (Object) stack).meldrite$loadCapabilities(data);
    }

    public static void applyItemMeta(ItemStack stack, Item item, CompoundTag tag, Map<String, Object> extensions) {
        ((Access) (Object) stack).meldrite$applyItemMeta(item, tag, capabilities(extensions));
    }

    private static CompoundTag capabilities(Map<String, Object> extensions) {
        // Metadata without an explicit payload leaves the stack's existing providers intact.
        if (extensions.isEmpty()) return null;
        if (!extensions.keySet().equals(java.util.Set.of("ForgeCaps"))
                || !(extensions.get("ForgeCaps") instanceof Map<?, ?> capabilities)) {
            throw new IllegalArgumentException("UNSUPPORTED_NATIVE_ITEM_EXTENSIONS: " + extensions.keySet());
        }
        return NativeItemMetadata.encode(dev.meldrite.paper.facade.ItemNbtData.compound(capabilities));
    }
}
