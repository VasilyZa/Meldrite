package dev.meldrite.v1201.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Scoped plugin reads retain the native factory and its original rejection exception. */
public final class NativeItemDeserialization {
    private static final ThreadLocal<Read> CURRENT = new ThreadLocal<>();

    private NativeItemDeserialization() { }

    public static ItemStack read(CompoundTag tag) {
        // Native validation and providers own their copy, including when initialization fails.
        Read previous = CURRENT.get();
        Read read = new Read(tag.copy());
        CURRENT.set(read);
        try {
            ItemStack stack = ItemStack.of(read.tag);
            if (stack == ItemStack.EMPTY) {
                if (read.failure != null) throw read.failure;
                throw new IllegalArgumentException("NATIVE_ITEM_DESERIALIZATION_REJECTED: " + tag.getString("id"));
            }
            return stack;
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }

    /** Called on constructor failure, including native reads before the plugin host starts. */
    public static void recordFailure(CompoundTag tag, RuntimeException failure) {
        Read read = CURRENT.get();
        if (read == null) CURRENT.remove();
        else if (read.tag == tag) read.failure = failure;
    }

    private static final class Read {
        private final CompoundTag tag;
        private RuntimeException failure;

        private Read(CompoundTag tag) { this.tag = tag; }
    }
}
