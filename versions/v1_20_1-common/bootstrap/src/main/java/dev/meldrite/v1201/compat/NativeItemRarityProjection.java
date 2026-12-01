package dev.meldrite.v1201.compat;

import io.papermc.paper.inventory.ItemRarity;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.text.format.TextColor;
import net.minecraft.world.item.Rarity;

/** Publishes native rarity identities while evaluating Mod style operators at the API call. */
public final class NativeItemRarityProjection {
    private static volatile State state;

    private NativeItemRarityProjection() { }

    public static synchronized void bind() {
        State current = state;
        if (current != null) {
            for (Rarity rarity : Rarity.values()) rarity(rarity);
            return;
        }
        try {
            ItemRarity.class.getDeclaredMethod("meldrite$nativeRegistryProjection");
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("ItemRarity was loaded without the native rarity API transform", failure);
        }
        var aliases = new HashMap<String, ItemRarity>();
        var names = new HashSet<String>();
        for (ItemRarity rarity : ItemRarity.values()) {
            aliases.put(rarity.name(), rarity);
            names.add(rarity.name());
        }
        var rarities = new HashMap<Rarity, ItemRarity>();
        var extensions = new HashMap<ItemRarity, Rarity>();
        var additions = new ArrayList<ItemRarity>();
        try {
            var constructor = MethodHandles.privateLookupIn(ItemRarity.class, MethodHandles.lookup())
                    .findConstructor(ItemRarity.class, MethodType.methodType(void.class, String.class, int.class, TextColor.class));
            int ordinal = ItemRarity.values().length;
            for (Rarity rarity : Rarity.values()) {
                ItemRarity projected = aliases.get(rarity.name());
                if (projected == null) {
                    String name = NativeEnumExtension.enumName(rarity.name());
                    if (!names.add(name)) throw new IllegalStateException("Native item rarity enum name collision: " + rarity.name());
                    // The transformed getter resolves this deferred field through the native style operator.
                    projected = (ItemRarity) constructor.invoke(name, ordinal++, (TextColor) null);
                    additions.add(projected);
                    extensions.put(projected, rarity);
                }
                rarities.put(rarity, projected);
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native item rarities", failure);
        }
        NativeEnumExtension.publish(ItemRarity.class, additions);
        state = new State(Map.copyOf(rarities), Map.copyOf(extensions));
    }

    public static ItemRarity rarity(Rarity rarity) {
        State current = state;
        if (current == null) throw new IllegalStateException("NATIVE_ITEM_RARITIES_NOT_BOUND");
        ItemRarity projected = current.rarities.get(Objects.requireNonNull(rarity, "rarity"));
        if (projected == null) throw new IllegalStateException("ITEM_RARITY_PUBLICATION_AFTER_PLUGIN_START: " + rarity.name());
        return projected;
    }

    /** Null retains the locked API's colors for its original constants. */
    public static TextColor color(ItemRarity rarity) {
        State current = state;
        Rarity nativeRarity = current == null ? null : current.extensions.get(rarity);
        return nativeRarity == null ? null : NativeItemExtensions.rarityColor(nativeRarity);
    }

    private record State(Map<Rarity, ItemRarity> rarities, Map<ItemRarity, Rarity> extensions) { }
}
