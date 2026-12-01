package dev.meldrite.v1201.compat;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.*;

/** Lossless 1.20.1 item-tag representation across the profile/native boundary. */
public final class NativeItemMetadata {
    private NativeItemMetadata() {}

    public static CompoundTag encode(Map<String, Object> values) {
        CompoundTag tag = new CompoundTag();
        values.forEach((key, value) -> tag.put(key, encodeValue(value)));
        return tag;
    }

    private static Tag encodeValue(Object value) {
        if (value instanceof Byte number) return ByteTag.valueOf(number);
        if (value instanceof Short number) return ShortTag.valueOf(number);
        if (value instanceof Integer number) return IntTag.valueOf(number);
        if (value instanceof Long number) return LongTag.valueOf(number);
        if (value instanceof Float number) return FloatTag.valueOf(number);
        if (value instanceof Double number) return DoubleTag.valueOf(number);
        if (value instanceof Boolean flag) return ByteTag.valueOf(flag);
        if (value instanceof String text) return StringTag.valueOf(text);
        if (value instanceof UUID id) return NbtUtils.createUUID(id);
        if (value instanceof byte[] array) return new ByteArrayTag(array.clone());
        if (value instanceof int[] array) return new IntArrayTag(array.clone());
        if (value instanceof long[] array) return new LongArrayTag(array.clone());
        if (value instanceof Map<?, ?> map) {
            CompoundTag compound = new CompoundTag();
            map.forEach((key, entry) -> compound.put(String.class.cast(key), encodeValue(entry)));
            return compound;
        }
        if (value instanceof List<?> list) {
            ListTag entries = new ListTag();
            for (Object entry : list) {
                if (!entries.add(encodeValue(entry))) throw new IllegalArgumentException("MIXED_NBT_LIST_TYPES");
            }
            return entries;
        }
        throw new IllegalArgumentException("UNSUPPORTED_NBT_VALUE: " + (value == null ? "null" : value.getClass()));
    }

    public static Map<String, Object> decode(CompoundTag tag) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (tag != null) for (String key : tag.getAllKeys()) result.put(key, decodeValue(tag.get(key)));
        return result;
    }

    private static Object decodeValue(Tag tag) {
        return switch (tag.getId()) {
            case Tag.TAG_BYTE -> ((NumericTag) tag).getAsByte();
            case Tag.TAG_SHORT -> ((NumericTag) tag).getAsShort();
            case Tag.TAG_INT -> ((NumericTag) tag).getAsInt();
            case Tag.TAG_LONG -> ((NumericTag) tag).getAsLong();
            case Tag.TAG_FLOAT -> ((NumericTag) tag).getAsFloat();
            case Tag.TAG_DOUBLE -> ((NumericTag) tag).getAsDouble();
            case Tag.TAG_STRING -> tag.getAsString();
            case Tag.TAG_BYTE_ARRAY -> ((ByteArrayTag) tag).getAsByteArray().clone();
            case Tag.TAG_INT_ARRAY -> ((IntArrayTag) tag).getAsIntArray().clone();
            case Tag.TAG_LONG_ARRAY -> ((LongArrayTag) tag).getAsLongArray().clone();
            case Tag.TAG_COMPOUND -> decode((CompoundTag) tag);
            case Tag.TAG_LIST -> {
                List<Object> values = new ArrayList<>();
                for (Tag element : (ListTag) tag) values.add(decodeValue(element));
                yield values;
            }
            default -> throw new IllegalArgumentException("UNSUPPORTED_NBT_TYPE: " + tag.getId());
        };
    }
}
