package dev.meldrite.plugin.classloading;

import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Resolves legacy server names to the actual host classes exposed by native routes. */
public final class LegacyClassLookup {
    @FunctionalInterface interface GlobalClasses {
        java.util.Optional<Class<?>> find(String name, boolean initialize) throws ClassNotFoundException;
    }
    private static final java.util.concurrent.ConcurrentMap<ClassLoader, GlobalClasses> globalClasses = new java.util.concurrent.ConcurrentHashMap<>();
    static AutoCloseable bindGlobal(ClassLoader loader, GlobalClasses lookup) {
        if (globalClasses.putIfAbsent(java.util.Objects.requireNonNull(loader), lookup) != null)
            throw new IllegalStateException("GLOBAL_LIBRARY_SOURCE_ALREADY_BOUND");
        return () -> globalClasses.remove(loader, lookup);
    }
    @FunctionalInterface public interface MemberNames {
        List<String> resolve(Class<?> owner, String name, boolean method, Class<?>[] parameters, boolean declared);
    }
    private record Mappings(UnaryOperator<String> classes, MemberNames members) {}
    private static volatile Mappings defaultMappings = new Mappings(name -> name,
            (owner, name, method, parameters, declared) -> List.of());
    private static final java.util.concurrent.ConcurrentMap<String, Mappings> mappingNamespaces =
            new java.util.concurrent.ConcurrentHashMap<>();


    private LegacyClassLookup() {}

    public static void bindMappings(UnaryOperator<String> names, MemberNames members) {
        defaultMappings = new Mappings(Objects.requireNonNull(names), Objects.requireNonNull(members));
    }

    /** Binds an explicit source namespace for transformed reflection calls. */
    public static void bindMappings(String namespace, UnaryOperator<String> names, MemberNames members) {
        mappingNamespaces.put(Objects.requireNonNull(namespace),
                new Mappings(Objects.requireNonNull(names), Objects.requireNonNull(members)));
    }

    private static Mappings mappings(String namespace) {
        Mappings mappings = mappingNamespaces.get(namespace);
        if (mappings == null) throw new IllegalStateException("REFLECTION_MAPPING_NAMESPACE_UNBOUND: " + namespace);
        return mappings;
    }

    public static Field getField(Class<?> owner, String name) throws NoSuchFieldException {
        return field(owner, name, false, defaultMappings);
    }

    public static Field getDeclaredField(Class<?> owner, String name) throws NoSuchFieldException {
        return field(owner, name, true, defaultMappings);
    }

    public static Field getField(Class<?> owner, String name, String namespace) throws NoSuchFieldException {
        return field(owner, name, false, mappings(namespace));
    }

    public static Field getDeclaredField(Class<?> owner, String name, String namespace) throws NoSuchFieldException {
        return field(owner, name, true, mappings(namespace));
    }

    private static Field field(Class<?> owner, String name, boolean declared, Mappings mappings) throws NoSuchFieldException {
        try { return declared ? owner.getDeclaredField(name) : owner.getField(name); }
        catch (NoSuchFieldException original) {
            for (String mapped : mappings.members.resolve(owner, name, false, null, declared)) {
                try { return declared ? owner.getDeclaredField(mapped) : owner.getField(mapped); }
                catch (NoSuchFieldException ignored) { }
            }
            throw original;
        }
    }

    public static Method getMethod(Class<?> owner, String name, Class<?>... parameters) throws NoSuchMethodException {
        return method(owner, name, parameters, false, defaultMappings);
    }

    public static Method getDeclaredMethod(Class<?> owner, String name, Class<?>... parameters) throws NoSuchMethodException {
        return method(owner, name, parameters, true, defaultMappings);
    }

    public static Method getMethod(Class<?> owner, String name, Class<?>[] parameters, String namespace)
            throws NoSuchMethodException {
        return method(owner, name, parameters, false, mappings(namespace));
    }

    public static Method getDeclaredMethod(Class<?> owner, String name, Class<?>[] parameters, String namespace)
            throws NoSuchMethodException {
        return method(owner, name, parameters, true, mappings(namespace));
    }

    private static Method method(Class<?> owner, String name, Class<?>[] parameters, boolean declared, Mappings mappings)
            throws NoSuchMethodException {
        try { return declared ? owner.getDeclaredMethod(name, parameters) : owner.getMethod(name, parameters); }
        catch (NoSuchMethodException original) {
            for (String mapped : mappings.members.resolve(owner, name, true, parameters, declared)) {
                try { return declared ? owner.getDeclaredMethod(mapped, parameters) : owner.getMethod(mapped, parameters); }
                catch (NoSuchMethodException ignored) { }
            }
            throw original;
        }
    }

    public static Class<?> forName(String name) throws ClassNotFoundException {
        return forName(name, true, callerLoader(), defaultMappings);
    }

    public static Class<?> forName(String name, String namespace) throws ClassNotFoundException {
        return forName(name, true, callerLoader(), mappings(namespace));
    }

    /** ClassLoader lookup resolves aliases without triggering class initialization. */
    public static Class<?> loadClass(ClassLoader loader, String name) throws ClassNotFoundException {
        return loadClass(loader, name, defaultMappings);
    }

    public static Class<?> loadClass(ClassLoader loader, String name, String namespace) throws ClassNotFoundException {
        return loadClass(loader, name, mappings(namespace));
    }

    private static Class<?> loadClass(ClassLoader loader, String name, Mappings mappings) throws ClassNotFoundException {
        Objects.requireNonNull(loader, "loader");
        Objects.requireNonNull(name, "name");
        // Unlike Class.forName, ClassLoader.loadClass accepts binary names only.
        if (name.startsWith("[") || name.indexOf('/') >= 0) return loader.loadClass(name);
        return forName(name, false, loader, mappings);
    }

    public static Class<?> forName(String name, boolean initialize, ClassLoader requestedLoader)
            throws ClassNotFoundException {
        return forName(name, initialize, requestedLoader, defaultMappings);
    }

    public static Class<?> forName(String name, boolean initialize, ClassLoader requestedLoader, String namespace)
            throws ClassNotFoundException {
        return forName(name, initialize, requestedLoader, mappings(namespace));
    }

    private static Class<?> forName(String name, boolean initialize, ClassLoader requestedLoader, Mappings mappings)
            throws ClassNotFoundException {
        String mapped = mappings.classes.apply(name);
        // The three-argument Class.forName contract treats a null loader as the
        // bootstrap loader.  Only the one-argument compatibility shim should
        // infer the caller's plugin loader.
        ClassLoader loader = requestedLoader;
        if (loader != null) {
            GlobalClasses globals = globalClasses.get(loader);
            if (globals != null) {
                var found = globals.find(mapped, initialize);
                if (found.isPresent()) return found.get();
            }
        }
        if (!mapped.equals(name)) {
            try {
                return Class.forName(mapped, initialize, LegacyClassLookup.class.getClassLoader());
            } catch (ClassNotFoundException ignored) {
                // Continue with the caller loader for plugin-owned aliases.
            }
        }
        try {
            // Preserve Class.forName semantics for plugin-owned and relocated classes,
            // including the bootstrap-only behavior when loader is null.
            return Class.forName(name, initialize, loader);
        } catch (ClassNotFoundException original) {
            if (mapped.equals(name)) {
                throw original;
            }
            try {
                return Class.forName(mapped, initialize, loader);
            } catch (ClassNotFoundException ignored) {
                return Class.forName(mapped, initialize, LegacyClassLookup.class.getClassLoader());
            }
        }
    }

    private static ClassLoader callerLoader() {
        return java.lang.StackWalker.getInstance(java.lang.StackWalker.Option.RETAIN_CLASS_REFERENCE)
                .walk(frames -> frames
                        .filter(frame -> frame.getDeclaringClass() != LegacyClassLookup.class)
                        .findFirst()
                        .map(frame -> frame.getDeclaringClass().getClassLoader())
                        .orElse(LegacyClassLookup.class.getClassLoader()));
    }
}
