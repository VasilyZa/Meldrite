package dev.meldrite.v1201.compat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.function.Supplier;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;

/** Selects the native anvil associated with the synchronous Bukkit event. */
public final class NativeAnvilContext {
    private static final ThreadLocal<Deque<AnvilMenu>> HANDLERS = new ThreadLocal<>();
    private NativeAnvilContext() {}

    public static AnvilMenu current() {
        Deque<AnvilMenu> handlers = HANDLERS.get();
        return handlers == null ? null : handlers.peek();
    }

    public static <T> T withHandlerResult(AbstractContainerMenu handler, Supplier<T> action) {
        if (!(handler instanceof AnvilMenu anvil)) return action.get();
        Deque<AnvilMenu> handlers = HANDLERS.get();
        if (handlers == null) {
            handlers = new ArrayDeque<>();
            HANDLERS.set(handlers);
        }
        handlers.push(anvil);
        refreshContainer(anvil);
        try {
            return action.get();
        } finally {
            handlers.pop();
            if (handlers.isEmpty()) HANDLERS.remove();
            refreshContainer(anvil);
        }
    }

    private static void refreshContainer(AnvilMenu handler) {
        if (handler instanceof org.bukkit.craftbukkit.v1_20_R1.inventory.CraftAnvilScreenHandler custom) {
            custom.getCraftInventory().refreshContainer();
        }
    }

    public static void withHandler(AbstractContainerMenu handler, Runnable action) {
        withHandlerResult(handler, () -> { action.run(); return null; });
    }
}
