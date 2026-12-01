package org.bukkit.craftbukkit.v1_20_R1.tag;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.gameevent.GameEvent;

public final class CraftGameEventTag extends CraftTag<GameEvent, org.bukkit.GameEvent> {
    public CraftGameEventTag(Registry<GameEvent> registry, TagKey<GameEvent> tag) { super(registry, tag); }
    @Override protected GameEvent toNative(org.bukkit.GameEvent event) {
        return registry.getOptional(new ResourceLocation(event.getKey().getNamespace(), event.getKey().getKey())).orElse(null);
    }
    @Override protected org.bukkit.GameEvent toBukkit(GameEvent event) {
        var id = registry.getKey(event);
        return org.bukkit.Registry.GAME_EVENT.get(new org.bukkit.NamespacedKey(id.getNamespace(), id.getPath()));
    }
}
