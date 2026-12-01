package dev.meldrite.v1201.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import sun.misc.Unsafe;

/** Shared publication of native registry constants before plugins initialize enum caches. */
final class NativeEnumExtension {
    private static final Unsafe UNSAFE = unsafe();

    private NativeEnumExtension() { }

    static <E extends Enum<E>> void publish(Class<E> type, List<E> additions) {
        if (additions.isEmpty()) return;
        try {
            E[] old = type.getEnumConstants();
            E[] values = Arrays.copyOf(old, old.length + additions.size());
            var names = new HashSet<String>();
            for (E value : old) names.add(value.name());
            for (int index = 0; index < additions.size(); index++) {
                E value = additions.get(index);
                if (value.getDeclaringClass() != type || value.ordinal() != old.length + index) {
                    throw new IllegalStateException("Non-contiguous native " + type.getSimpleName() + " ordinal");
                }
                if (!names.add(value.name())) {
                    throw new IllegalStateException("Duplicate native " + type.getSimpleName() + " name " + value.name());
                }
                values[value.ordinal()] = value;
            }
            Field storage = field(type, "$VALUES");
            if (storage.getType() != values.getClass() || !storage.isSynthetic()) {
                throw new IllegalStateException("Unexpected Paper " + type.getSimpleName() + " enum layout");
            }
            Object base = UNSAFE.staticFieldBase(storage);
            long offset = UNSAFE.staticFieldOffset(storage);
            long constants = UNSAFE.objectFieldOffset(Class.class.getDeclaredField("enumConstants"));
            long directory = UNSAFE.objectFieldOffset(Class.class.getDeclaredField("enumConstantDirectory"));
            UNSAFE.putObjectVolatile(base, offset, values);
            // Class keeps a separate universe for valueOf, EnumSet and EnumMap.
            UNSAFE.putObjectVolatile(type, constants, null);
            UNSAFE.putObjectVolatile(type, directory, null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not publish the native " + type.getSimpleName() + " enum", failure);
        }
    }

    static String enumName(String key) {
        // Encode separators, including underscores, to preserve the complete registry identity.
        var name = new StringBuilder("MOD_");
        key.codePoints().forEach(character -> {
            if (character >= 'a' && character <= 'z' || character >= '0' && character <= '9') {
                name.appendCodePoint(Character.toUpperCase(character));
            } else {
                name.append('_').append(Integer.toHexString(character).toUpperCase(Locale.ROOT)).append('_');
            }
        });
        return name.toString();
    }

    /** Rebuilds an API enum's companion index before plugin code can retain it. */
    static void replaceStaticField(Class<?> owner, String name, Object expected, Object replacement) {
        try {
            Field storage = field(owner, name);
            if (!Modifier.isStatic(storage.getModifiers()) || !storage.getType().isInstance(replacement)) {
                throw new IllegalStateException("Unexpected native enum index layout: " + owner.getName() + "." + name);
            }
            Object base = UNSAFE.staticFieldBase(storage);
            long offset = UNSAFE.staticFieldOffset(storage);
            if (!UNSAFE.compareAndSwapObject(base, offset, expected, replacement)) {
                throw new IllegalStateException("Native enum index changed during publication: " + owner.getName() + "." + name);
            }
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Could not publish native enum index " + owner.getName() + "." + name, failure);
        }
    }

    static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static Unsafe unsafe() {
        try {
            return (Unsafe) field(Unsafe.class, "theUnsafe").get(null);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Cannot publish native enum constants on this JVM", failure);
        }
    }
}
