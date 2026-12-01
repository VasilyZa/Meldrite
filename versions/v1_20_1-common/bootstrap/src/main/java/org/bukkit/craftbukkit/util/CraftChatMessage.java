package org.bukkit.craftbukkit.util;

import com.google.gson.JsonParseException;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.bukkit.ChatColor;

/** Legacy package entry point retained for plugins compiled against CraftBukkit. */
public final class CraftChatMessage {
    private CraftChatMessage() {}

    public static Component fromStringOrNull(String message) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromStringOrNull(message); }
    public static Component fromStringOrNull(String message, boolean keepNewlines) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromStringOrNull(message, keepNewlines);
    }
    public static Component[] fromString(String message) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromString(message); }
    public static Component[] fromString(String message, boolean keepNewlines) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromString(message, keepNewlines);
    }
    public static Component[] fromString(String message, boolean keepNewlines, boolean plain) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromString(message, keepNewlines, plain);
    }
    public static String toJSON(Component component) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.toJSON(component); }
    public static String toJSONOrNull(Component component) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.toJSONOrNull(component); }
    public static Component fromJSON(String json) throws JsonParseException { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromJSON(json); }
    public static Component fromJSONOrNull(String json) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromJSONOrNull(json); }
    public static Component fromJSONOrString(String message) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromJSONOrString(message); }
    public static Component fromJSONOrString(String message, boolean keepNewlines) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromJSONOrString(message, keepNewlines);
    }
    public static String fromStringToJSON(String message) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromStringToJSON(message); }
    public static String fromStringToJSON(String message, boolean keepNewlines) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromStringToJSON(message, keepNewlines);
    }
    public static String fromStringOrNullToJSON(String message) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromStringOrNullToJSON(message);
    }
    public static String fromJSONOrStringToJSON(String message) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromJSONOrStringToJSON(message);
    }
    public static String fromJSONOrStringToJSON(String message, boolean keepNewlines) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromJSONOrStringToJSON(message, keepNewlines);
    }
    public static String fromJSONOrStringOrNullToJSON(String message) {
        return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromJSONOrStringOrNullToJSON(message);
    }
    public static String fromJSONComponent(String json) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromJSONComponent(json); }
    public static String fromComponent(Component component) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.fromComponent(component); }
    public static ChatFormatting getColor(ChatColor color) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.getColor(color); }
    public static ChatColor getColor(ChatFormatting formatting) { return org.bukkit.craftbukkit.v1_20_R1.util.CraftChatMessage.getColor(formatting); }
}
