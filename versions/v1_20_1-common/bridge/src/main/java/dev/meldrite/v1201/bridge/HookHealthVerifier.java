package dev.meldrite.v1201.bridge;

import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

/** Checks the event ingress binding and caller-supplied native type metadata before READY. */
public final class HookHealthVerifier {
    /** Gateway route identifier retained by the gateway-only verification API. */
    public static final String BLOCK_BREAK = "block-break.pre-commit";
    private HookHealthVerifier() {}

    /** Verifies the ingress binding for this route. Injection and event execution need runtime evidence. */
    public static void verify(HookGateway gateway) {
        if (gateway == null || !gateway.ready()) {
            throw new IllegalStateException("MISSING_REQUIRED_HOOK: " + BLOCK_BREAK
                    + " [scope=gateway-binding, reason=event-ingress-unbound]");
        }
    }

    /** Verifies transformed type relationships using class metadata. */
    public static void verify(HookGateway gateway, Iterable<Binding> bindings) {
        verify(gateway);
        Objects.requireNonNull(bindings, "bindings");
        for (Binding binding : bindings) {
            Class<?> nativeType;
            Class<?> accessType;
            try {
                nativeType = binding.nativeType().get();
                accessType = binding.accessType().get();
            } catch (RuntimeException | LinkageError failure) {
                throw new IllegalStateException("MISSING_REQUIRED_HOOK: " + binding.name()
                        + " [scope=metadata-only, reason=type-resolution-failed]", failure);
            }
            if (nativeType == null || accessType == null || !accessType.isAssignableFrom(nativeType)) {
                throw new IllegalStateException("MISSING_REQUIRED_HOOK: " + binding.name()
                        + " [scope=metadata-only, native=" + typeName(nativeType)
                        + ", access=" + typeName(accessType) + ", reason=required-type-binding-missing]");
            }
        }
    }

    /** Identifiers covered by the gateway-only overload. Native obligations are supplied by bootstrap. */
    public static Set<String> required() { return Set.of(BLOCK_BREAK); }

    private static String typeName(Class<?> type) {
        return type == null ? "<unavailable>" : type.getName();
    }

    /** Defers type resolution until this named metadata check so linkage failures retain their diagnostic. */
    public record Binding(String name, Supplier<Class<?>> nativeType, Supplier<Class<?>> accessType) {
        public Binding {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(nativeType, "nativeType");
            Objects.requireNonNull(accessType, "accessType");
        }
    }
}
