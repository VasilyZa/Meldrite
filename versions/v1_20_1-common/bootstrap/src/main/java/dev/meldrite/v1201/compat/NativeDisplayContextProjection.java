package dev.meldrite.v1201.compat;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import net.minecraft.world.item.ItemDisplayContext;
import org.bukkit.entity.ItemDisplay.ItemDisplayTransform;

/** Binds display transforms to native identities without depending on signed wire ids or ordinals. */
public final class NativeDisplayContextProjection {
    private static volatile State state;

    private NativeDisplayContextProjection() { }

    public static synchronized void bind() {
        if (state != null) {
            for (ItemDisplayContext context : ItemDisplayContext.values()) transform(context);
            return;
        }
        var names = new HashSet<String>();
        for (ItemDisplayTransform transform : ItemDisplayTransform.values()) names.add(transform.name());
        var serializedNames = new HashSet<String>();
        var transforms = new HashMap<ItemDisplayContext, ItemDisplayTransform>();
        var contexts = new HashMap<ItemDisplayTransform, ItemDisplayContext>();
        var additions = new ArrayList<ItemDisplayTransform>();
        try {
            var constructor = MethodHandles.privateLookupIn(ItemDisplayTransform.class, MethodHandles.lookup())
                    .findConstructor(ItemDisplayTransform.class, MethodType.methodType(void.class, String.class, int.class));
            int ordinal = ItemDisplayTransform.values().length;
            for (ItemDisplayContext context : ItemDisplayContext.values()) {
                String key = context.getSerializedName();
                if (!serializedNames.add(key)) throw new IllegalStateException("Duplicate native display context identity: " + key);
                ItemDisplayTransform transform = vanilla(context);
                if (transform == null) {
                    String name = NativeEnumExtension.enumName(key);
                    if (!names.add(name)) throw new IllegalStateException("Native display transform enum name collision: " + key);
                    transform = (ItemDisplayTransform) constructor.invoke(name, ordinal++);
                    additions.add(transform);
                }
                transforms.put(context, transform);
                contexts.put(transform, context);
            }
        } catch (RuntimeException | Error failure) {
            throw failure;
        } catch (Throwable failure) {
            throw new IllegalStateException("Could not construct native display transforms", failure);
        }
        NativeEnumExtension.publish(ItemDisplayTransform.class, additions);
        state = new State(Map.copyOf(transforms), Map.copyOf(contexts));
    }

    public static ItemDisplayTransform transform(ItemDisplayContext context) {
        Objects.requireNonNull(context, "context");
        State current = state;
        ItemDisplayTransform transform = current == null ? vanilla(context) : current.transforms.get(context);
        if (transform == null) throw new IllegalStateException("DISPLAY_CONTEXT_PUBLICATION_AFTER_PLUGIN_START: " + context.getSerializedName());
        return transform;
    }

    public static ItemDisplayContext context(ItemDisplayTransform transform) {
        Objects.requireNonNull(transform, "transform");
        State current = state;
        if (current != null) {
            ItemDisplayContext context = current.contexts.get(transform);
            if (context == null) throw new IllegalArgumentException("BUKKIT_DISPLAY_TRANSFORM_HAS_NO_NATIVE_IDENTITY: " + transform.name());
            return context;
        }
        for (ItemDisplayContext context : ItemDisplayContext.values()) {
            if (vanilla(context) == transform) return context;
        }
        throw new IllegalStateException("NATIVE_DISPLAY_CONTEXTS_NOT_BOUND: " + transform.name());
    }

    private static ItemDisplayTransform vanilla(ItemDisplayContext context) {
        return switch (context) {
            case NONE -> ItemDisplayTransform.NONE;
            case THIRD_PERSON_LEFT_HAND -> ItemDisplayTransform.THIRDPERSON_LEFTHAND;
            case THIRD_PERSON_RIGHT_HAND -> ItemDisplayTransform.THIRDPERSON_RIGHTHAND;
            case FIRST_PERSON_LEFT_HAND -> ItemDisplayTransform.FIRSTPERSON_LEFTHAND;
            case FIRST_PERSON_RIGHT_HAND -> ItemDisplayTransform.FIRSTPERSON_RIGHTHAND;
            case HEAD -> ItemDisplayTransform.HEAD;
            case GUI -> ItemDisplayTransform.GUI;
            case GROUND -> ItemDisplayTransform.GROUND;
            case FIXED -> ItemDisplayTransform.FIXED;
            default -> null;
        };
    }

    private record State(Map<ItemDisplayContext, ItemDisplayTransform> transforms,
                         Map<ItemDisplayTransform, ItemDisplayContext> contexts) { }
}
