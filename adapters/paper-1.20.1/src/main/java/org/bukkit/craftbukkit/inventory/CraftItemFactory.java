package org.bukkit.craftbukkit.inventory;

import org.bukkit.configuration.serialization.ConfigurationSerialization;

/** Craft entry point uses the profile's single native metadata implementation. */
public final class CraftItemFactory extends dev.meldrite.paper.facade.ItemFactoryAdapter {
    private static final CraftItemFactory INSTANCE = new CraftItemFactory();
    private CraftItemFactory() {
        ConfigurationSerialization.registerClass(CraftMetaItem.SerializableMeta.class, "ItemMeta");
    }
    public static CraftItemFactory instance() { return INSTANCE; }
}
