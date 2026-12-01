package dev.meldrite.v1201.compat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.storage.loot.LootDataId;
import net.minecraft.world.level.storage.loot.LootDataManager;
import net.minecraft.world.level.storage.loot.LootDataType;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.v1_20_R1.CraftLootTable;

public final class NativeLootTables {
    private NativeLootTables() {}
    public static CraftLootTable get(LootDataManager manager, ResourceLocation id) {
        var table = manager.getElement(new LootDataId<>(LootDataType.TABLE, id));
        return table == null ? null : new CraftLootTable(new NamespacedKey(id.getNamespace(), id.getPath()), table);
    }
}
