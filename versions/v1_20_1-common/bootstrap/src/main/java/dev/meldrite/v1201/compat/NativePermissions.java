package dev.meldrite.v1201.compat;

import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.kyori.adventure.util.TriState;
import net.minecraft.commands.CommandSourceStack;

/** Optional native permission provider. Unset decisions retain Bukkit's permission rules. */
public final class NativePermissions {
    private static final ThreadLocal<Boolean> LOCAL_QUERY = new ThreadLocal<>();
    private static volatile Provider provider;

    private record Provider(BiFunction<CommandSourceStack, String, TriState> query,
                            Supplier<Set<String>> nodes) { }

    private NativePermissions() { }

    public static void bind(BiFunction<CommandSourceStack, String, TriState> query) {
        bind(query, Set::of);
    }

    public static void bind(BiFunction<CommandSourceStack, String, TriState> query, Supplier<Set<String>> nodes) {
        provider = new Provider(Objects.requireNonNull(query, "query"), Objects.requireNonNull(nodes, "nodes"));
    }

    /** Reads Bukkit defaults and attachments without re-entering the native provider. */
    public static <T> T withoutProvider(Supplier<T> query) {
        Objects.requireNonNull(query, "query");
        if (Boolean.TRUE.equals(LOCAL_QUERY.get())) return query.get();
        LOCAL_QUERY.set(true);
        try { return query.get(); }
        finally { LOCAL_QUERY.remove(); }
    }

    static boolean isAvailable() { return provider != null && !Boolean.TRUE.equals(LOCAL_QUERY.get()); }

    static Set<String> knownNodes() {
        var current = provider;
        return current == null || Boolean.TRUE.equals(LOCAL_QUERY.get())
                ? Set.of() : Set.copyOf(Objects.requireNonNull(current.nodes().get(), "native permission nodes"));
    }

    static TriState query(CommandSourceStack source, String node) {
        var current = provider;
        return current == null || source == null || Boolean.TRUE.equals(LOCAL_QUERY.get())
                ? TriState.NOT_SET : Objects.requireNonNull(current.query().apply(source, node));
    }
}
