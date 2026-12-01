package dev.meldrite.v1201.compat;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import org.bukkit.Bukkit;
import org.bukkit.craftbukkit.v1_20_R1.CraftServer;
import org.bukkit.inventory.CreativeCategory;

/** Keeps Mod creative tabs distinct and retains their native display-name translation keys. */
public final class NativeCreativeCategoryProjection {
    private static volatile State state;

    private NativeCreativeCategoryProjection() { }

    public static synchronized void bind() {
        var tabs = new HashMap<ResourceLocation, CreativeModeTab>();
        for (CreativeModeTab tab : BuiltInRegistries.CREATIVE_MODE_TAB) {
            if (tab.getType() == CreativeModeTab.Type.CATEGORY) {
                tabs.put(BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab), tab);
            }
        }
        State current = state;
        if (current != null) {
            if (!current.tabs.equals(tabs)) throw new IllegalStateException("NATIVE_CREATIVE_TABS_CHANGED_AFTER_PUBLICATION");
            return;
        }
        try {
            CreativeCategory.class.getDeclaredMethod("meldrite$nativeRegistryProjection");
        } catch (NoSuchMethodException failure) {
            throw new IllegalStateException("CreativeCategory was loaded without the native creative tab API transform", failure);
        }
        var names = new HashSet<String>();
        for (CreativeCategory category : CreativeCategory.values()) names.add(category.name());
        var categories = new HashMap<CreativeModeTab, CreativeCategory>();
        var extensions = new HashMap<CreativeCategory, CreativeModeTab>();
        var additions = new ArrayList<CreativeCategory>();
        try {
            var constructor = MethodHandles.privateLookupIn(CreativeCategory.class, MethodHandles.lookup())
                    .findConstructor(CreativeCategory.class, MethodType.methodType(void.class, String.class, int.class, String.class));
            var translation = NativeEnumExtension.field(CreativeCategory.class, "translationKey");
            int ordinal = CreativeCategory.values().length;
            for (ResourceLocation key : new java.util.TreeSet<>(tabs.keySet())) {
                CreativeModeTab tab = tabs.get(key);
                CreativeCategory category = vanillaCategory(key);
                if (category == null) {
                    String name = NativeEnumExtension.enumName(key.toString());
                    if (!names.add(name)) throw new IllegalStateException("Native creative category enum name collision: " + key);
                    String translationKey = tab.getDisplayName().getContents() instanceof TranslatableContents contents
                            ? contents.getKey() : null;
                    category = (CreativeCategory) constructor.invoke(name, ordinal++, translationKey);
                    // The old API constructor prefixes itemGroup. Native keys retain their exact namespace.
                    translation.set(category, translationKey);
                    additions.add(category);
                    extensions.put(category, tab);
                }
                categories.put(tab, category);
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native creative categories", failure);
        }
        NativeEnumExtension.publish(CreativeCategory.class, additions);
        state = new State(Map.copyOf(tabs), Map.copyOf(categories), Map.copyOf(extensions));
    }

    /** A Material has no item NBT, so any native stack of that item establishes category membership. */
    public static synchronized CreativeCategory category(Item item, RegistryAccess registries) {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(registries, "registries");
        State current = state;
        if (current == null) throw new IllegalStateException("NATIVE_CREATIVE_CATEGORIES_NOT_BOUND");
        if (!(Bukkit.getServer() instanceof CraftServer craft)) {
            throw new IllegalStateException("Bukkit server is not a native CraftServer");
        }
        var server = craft.getServer();
        if (!server.isSameThread()) throw new IllegalStateException("ASYNC_CREATIVE_TAB_CONTENT_ACCESS");
        // This is the native build path, including Forge's Mod content callback and feature filtering.
        CreativeModeTabs.tryRebuildTabContents(server.getWorldData().enabledFeatures(), false, registries);
        for (CreativeModeTab tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
            CreativeCategory category = current.categories.get(tab);
            if (category == null) throw new IllegalStateException("CREATIVE_CATEGORY_PUBLICATION_AFTER_PLUGIN_START: "
                    + BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab));
            for (var stack : tab.getDisplayItems()) {
                if (!stack.isEmpty() && stack.is(item)) return category;
            }
        }
        // Material.getCreativeCategory explicitly permits items absent from every creative category.
        return null;
    }

    /** Null retains the original API translation keys for its existing categories. */
    public static String translationKey(CreativeCategory category) {
        State current = state;
        CreativeModeTab tab = current == null ? null : current.extensions.get(category);
        if (tab == null) return null;
        if (tab.getDisplayName().getContents() instanceof TranslatableContents contents) return contents.getKey();
        throw new UnsupportedOperationException("NATIVE_CREATIVE_TAB_HAS_LITERAL_TITLE: "
                + BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab));
    }

    private static CreativeCategory vanillaCategory(ResourceLocation key) {
        if (!key.getNamespace().equals("minecraft")) return null;
        return switch (key.getPath()) {
            case "building_blocks", "colored_blocks", "natural", "natural_blocks" -> CreativeCategory.BUILDING_BLOCKS;
            case "functional" -> CreativeCategory.DECORATIONS;
            case "redstone", "redstone_blocks" -> CreativeCategory.REDSTONE;
            case "tools", "tools_and_utilities" -> CreativeCategory.TOOLS;
            case "combat" -> CreativeCategory.COMBAT;
            case "food_and_drinks" -> CreativeCategory.FOOD;
            case "ingredients" -> CreativeCategory.BREWING;
            case "spawn_eggs" -> CreativeCategory.MISC;
            default -> null;
        };
    }

    private record State(Map<ResourceLocation, CreativeModeTab> tabs, Map<CreativeModeTab, CreativeCategory> categories,
                         Map<CreativeCategory, CreativeModeTab> extensions) { }
}
