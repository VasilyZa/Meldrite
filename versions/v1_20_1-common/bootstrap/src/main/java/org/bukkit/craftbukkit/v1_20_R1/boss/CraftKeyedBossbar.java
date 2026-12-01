package org.bukkit.craftbukkit.v1_20_R1.boss;

import net.minecraft.server.bossevents.CustomBossEvent;
import org.bukkit.NamespacedKey;
import org.bukkit.boss.KeyedBossBar;

public class CraftKeyedBossbar extends CraftBossBar implements KeyedBossBar {
    public CraftKeyedBossbar(CustomBossEvent handle) { super(handle); }
    @Override public CustomBossEvent getHandle() { return (CustomBossEvent) super.getHandle(); }
    @Override public NamespacedKey getKey() {
        var id = getHandle().getTextId();
        return new NamespacedKey(id.getNamespace(), id.getPath());
    }
}
