package dev.meldrite.v1201.compat;

import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Vanilla/Fabric has no loader-owned root item data in the supported conversion contract. */
public final class NativeItemExtensions {
    private NativeItemExtensions() { }

    public static net.kyori.adventure.text.format.TextColor rarityColor(net.minecraft.world.item.Rarity rarity) {
        Integer color = rarity.color.getColor();
        if (color == null) throw new UnsupportedOperationException("NATIVE_ITEM_RARITY_HAS_NO_COLOR: " + rarity.name());
        return net.kyori.adventure.text.format.TextColor.color(color);
    }

    /** Retains the actual item identity when the native count is zero. */
    public static Item item(ItemStack stack) {
        return ((dev.meldrite.v1201.hook.ItemStackPaperAccessMixin) (Object) stack).meldrite$getItem();
    }

    public static float xpRepairRatio(ItemStack stack) { return 2.0F; }

    public static Map<String, Object> read(ItemStack stack) { return Map.of(); }

    public static void validateSerialized(CompoundTag tag) {
        if (tag.contains("ForgeCaps")) {
            throw new UnsupportedOperationException("UNSUPPORTED_NATIVE_ITEM_EXTENSIONS: ForgeCaps");
        }
    }

    public static void apply(ItemStack stack, Map<String, Object> extensions) {
        if (!extensions.isEmpty()) {
            throw new UnsupportedOperationException("UNSUPPORTED_NATIVE_ITEM_EXTENSIONS: " + extensions.keySet());
        }
    }

    public static void applyItemMeta(ItemStack stack, Item item, CompoundTag tag, Map<String, Object> extensions) {
        if (stack == ItemStack.EMPTY) throw new IllegalArgumentException("Cannot update the shared empty item stack");
        java.util.Objects.requireNonNull(item, "item");
        apply(stack, extensions);
        Item previousItem = item(stack);
        CompoundTag previousTag = stack.getTag() == null ? null : stack.getTag().copy();
        int previousCount = stack.getCount();
        var access = (dev.meldrite.v1201.hook.ItemStackPaperAccessMixin) (Object) stack;
        try {
            if (item != previousItem) access.meldrite$setItem(item);
            stack.setTag(tag);
        } catch (RuntimeException | Error failure) {
            if (item != previousItem) {
                try { access.meldrite$setItem(previousItem); }
                catch (RuntimeException | Error recoveryFailure) {
                    if (recoveryFailure != failure) failure.addSuppressed(recoveryFailure);
                }
            }
            // A rejected validator must not run again while restoring the original fields.
            try {
                access.meldrite$setTag(previousTag);
                access.meldrite$setCount(previousCount);
            }
            catch (RuntimeException | Error recoveryFailure) {
                if (recoveryFailure != failure) failure.addSuppressed(recoveryFailure);
            }
            throw failure;
        }
    }
}
