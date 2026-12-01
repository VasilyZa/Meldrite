package org.bukkit.craftbukkit.v1_20_R1.scoreboard;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

final class ScoreboardText {
    private static final GsonComponentSerializer JSON = GsonComponentSerializer.gson();
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private ScoreboardText() {}
    static net.minecraft.network.chat.Component nativeText(Component value) { return net.minecraft.network.chat.Component.Serializer.fromJson(JSON.serialize(value == null ? Component.empty() : value)); }
    static Component component(net.minecraft.network.chat.Component value) { return JSON.deserialize(net.minecraft.network.chat.Component.Serializer.toJson(value)); }
    static net.minecraft.network.chat.Component legacy(String value) {
        if (value == null) throw new IllegalArgumentException("Text cannot be null");
        return nativeText(LEGACY.deserialize(value));
    }
    static String legacy(net.minecraft.network.chat.Component value) { return LEGACY.serialize(component(value)); }
}
