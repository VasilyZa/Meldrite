package dev.meldrite.v1201.compat;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import net.kyori.adventure.util.Index;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.FireworkRocketItem.Shape;
import org.bukkit.FireworkEffect.Type;

/** Preserves native firework enum identities independently of their numeric NBT ids. */
public final class NativeFireworkShapeProjection {
    private static volatile State state;

    private NativeFireworkShapeProjection() { }

    public static synchronized void bind() {
        if (state != null) {
            for (Shape shape : Shape.values()) type(shape);
            return;
        }
        var names = new HashSet<String>();
        var indexKeys = new HashMap<Type, String>();
        Index<String, Type> oldIndex = Type.NAMES;
        for (Type type : Type.values()) {
            names.add(type.name());
            indexKeys.put(type, oldIndex.keyOrThrow(type));
        }
        var types = new HashMap<Shape, Type>();
        var shapes = new HashMap<Type, Shape>();
        var additions = new ArrayList<Type>();
        try {
            var constructor = MethodHandles.privateLookupIn(Type.class, MethodHandles.lookup())
                    .findConstructor(Type.class, MethodType.methodType(void.class, String.class, int.class, String.class));
            int ordinal = Type.values().length;
            for (Shape shape : Shape.values()) {
                Type type = vanilla(shape);
                if (type == null) {
                    String name = NativeEnumExtension.enumName(shape.name());
                    if (!names.add(name)) throw new IllegalStateException("Native firework enum name collision: " + shape.name());
                    type = (Type) constructor.invoke(name, ordinal++, shape.getName());
                    additions.add(type);
                    // The native display name may collide. The encoded enum identity remains unique.
                    indexKeys.put(type, name);
                }
                types.put(shape, type);
                shapes.put(type, shape);
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native firework shapes", failure);
        }
        State replacement = new State(Map.copyOf(types), Map.copyOf(shapes));
        if (!additions.isEmpty()) {
            var allTypes = new ArrayList<>(Arrays.asList(Type.values()));
            allTypes.addAll(additions);
            Index<String, Type> index = Index.create(indexKeys::get, allTypes);
            NativeEnumExtension.publish(Type.class, additions);
            NativeEnumExtension.replaceStaticField(Type.class, "NAMES", oldIndex, index);
        }
        state = replacement;
    }

    public static Type type(Shape shape) {
        Objects.requireNonNull(shape, "shape");
        State current = state;
        Type type = current == null ? vanilla(shape) : current.types.get(shape);
        if (type == null) throw new IllegalStateException("FIREWORK_SHAPE_PUBLICATION_AFTER_PLUGIN_START: " + shape.name());
        return type;
    }

    public static Shape shape(Type type) {
        Objects.requireNonNull(type, "type");
        State current = state;
        if (current != null) {
            Shape shape = current.shapes.get(type);
            if (shape == null) throw new IllegalArgumentException("BUKKIT_FIREWORK_TYPE_HAS_NO_NATIVE_IDENTITY: " + type.name());
            return shape;
        }
        for (Shape shape : Shape.values()) {
            if (vanilla(shape) == type) return shape;
        }
        throw new IllegalStateException("NATIVE_FIREWORK_SHAPES_NOT_BOUND: " + type.name());
    }

    /** Invalid ids stay in the metadata and fail at the typed API boundary. */
    public static Shape numericShape(CompoundTag tag) {
        int id = tag.getByte("Type");
        Shape shape = Shape.byId(id);
        if (shape.getId() != id) throw new UnsupportedOperationException("UNKNOWN_NATIVE_FIREWORK_TYPE: " + id);
        return shape;
    }

    private static Type vanilla(Shape shape) {
        return switch (shape) {
            case SMALL_BALL -> Type.BALL;
            case LARGE_BALL -> Type.BALL_LARGE;
            case STAR -> Type.STAR;
            case CREEPER -> Type.CREEPER;
            case BURST -> Type.BURST;
            default -> null;
        };
    }

    private record State(Map<Shape, Type> types, Map<Type, Shape> shapes) { }
}
