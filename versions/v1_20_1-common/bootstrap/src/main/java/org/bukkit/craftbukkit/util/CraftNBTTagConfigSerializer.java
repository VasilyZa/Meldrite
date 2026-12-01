package org.bukkit.craftbukkit.util;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;

/** Conversion used by Bukkit's YAML layer for Mojangson-compatible NBT values. */
public final class CraftNBTTagConfigSerializer {
    private static final Pattern INTEGER = Pattern.compile("[-+]?(?:0|[1-9][0-9]*)i", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOUBLE = Pattern.compile("[-+]?(?:[0-9]+[.]?|[0-9]*[.][0-9]+)(?:e[-+]?[0-9]+)?d", Pattern.CASE_INSENSITIVE);

    private CraftNBTTagConfigSerializer() {}

    public static Object serialize(Tag base) {
        if (base instanceof CompoundTag compound) {
            Map<String, Object> result = new HashMap<>();
            for (String key : compound.getAllKeys()) result.put(key, serialize(compound.get(key)));
            return result;
        }
        if (base instanceof ListTag list) {
            List<Object> result = new ArrayList<>(list.size());
            for (int i = 0; i < list.size(); i++) result.add(serialize(list.get(i)));
            return result;
        }
        if (base instanceof StringTag) return base.getAsString();
        if (base instanceof IntTag) return base.toString() + "i";
        return base.toString();
    }

    @SuppressWarnings("unchecked")
    public static Tag deserialize(Object object) {
        if (object instanceof Map<?, ?> map) {
            CompoundTag result = new CompoundTag();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!(entry.getKey() instanceof String key)) throw new IllegalArgumentException("NBT map keys must be strings");
                result.put(key, deserialize(entry.getValue()));
            }
            return result;
        }
        if (object instanceof List<?> list) {
            ListTag result = new ListTag();
            for (Object value : list) result.add(deserialize(value));
            return result;
        }
        if (object instanceof String string) {
            if (INTEGER.matcher(string).matches()) return IntTag.valueOf(Integer.parseInt(string.substring(0, string.length() - 1)));
            if (DOUBLE.matcher(string).matches()) return DoubleTag.valueOf(Double.parseDouble(string.substring(0, string.length() - 1)));
            try {
                Tag parsed = new TagParser(new StringReader(string)).readValue();
                if (parsed instanceof IntTag) return StringTag.valueOf(parsed.getAsString());
                if (parsed instanceof DoubleTag number) return StringTag.valueOf(Double.toString(number.getAsDouble()));
                return parsed;
            } catch (CommandSyntaxException ignored) {
                return StringTag.valueOf(string);
            }
        }
        throw new IllegalArgumentException("Could not deserialize NBT value: " + object);
    }
}
