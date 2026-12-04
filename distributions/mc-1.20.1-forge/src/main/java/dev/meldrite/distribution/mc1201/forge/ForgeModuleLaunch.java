package dev.meldrite.distribution.mc1201.forge;

import dev.meldrite.bootstrap.RuntimeAgent;

import java.io.File;
import java.io.IOException;
import java.lang.instrument.Instrumentation;
import java.lang.module.Configuration;
import java.lang.module.ModuleFinder;
import java.lang.module.ModuleReference;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Applies the locked installer arguments to a parent module layer in the current JVM. */
final class ForgeModuleLaunch {
    private ForgeModuleLaunch() { }

    static void launch(Path argumentsFile, Path bootstrap, String[] arguments) throws Throwable {
        Instrumentation instrumentation = RuntimeAgent.require();
        Arguments configuration = parse(argumentsFile);
        List<Path> paths = new ArrayList<>(configuration.modulePath());
        paths.add(bootstrap);
        ModuleFinder finder = ModuleFinder.of(paths.toArray(Path[]::new));
        Set<String> roots = finder.findAll().stream().map(reference -> reference.descriptor().name())
                .collect(Collectors.toSet());
        var resolved = ModuleLayer.boot().configuration().resolveAndBind(finder, ModuleFinder.ofSystem(), roots);
        ModuleLayer layer = defineParentLayer(instrumentation, resolved);
        for (Access access : configuration.access()) {
            Module source = module(layer, access.source());
            Module target = module(layer, access.target());
            Map<String, Set<Module>> packages = Map.of(access.packageName(), Set.of(target));
            instrumentation.redefineModule(source, Set.of(), access.open() ? Map.of() : packages,
                    access.open() ? packages : Map.of(), Set.of(), Map.of());
        }
        configuration.properties().forEach((name, value) -> {
            if (name.equals("java.net.preferIPv6Addresses")) System.getProperties().putIfAbsent(name, value);
            else System.setProperty(name, value);
        });
        ClassLoader loader = layer.findLoader("dev.meldrite.forge.launch");
        Class<?> entry = Class.forName("dev.meldrite.v1201.forge.launch.ForgeBootstrap", true, loader);
        try {
            entry.getMethod("launch", Instrumentation.class, String.class, String[].class)
                    .invoke(null, instrumentation, configuration.mainClass(), gameArguments(configuration.arguments(), arguments));
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    private static ModuleLayer defineParentLayer(Instrumentation instrumentation, Configuration configuration)
            throws ReflectiveOperationException {
        // Forge's game loader falls back to the platform loader for packages beyond its immediate
        // parents. Register the Forge modules where the JDK launcher normally publishes -p packages.
        instrumentation.redefineModule(Object.class.getModule(), Set.of(), Map.of(),
                Map.of("jdk.internal.loader", Set.of(ForgeModuleLaunch.class.getModule())), Set.of(), Map.of());
        var applicationLoader = Class.forName("jdk.internal.loader.ClassLoaders").getDeclaredMethod("appClassLoader");
        var loadModule = Class.forName("jdk.internal.loader.BuiltinClassLoader")
                .getDeclaredMethod("loadModule", ModuleReference.class);
        applicationLoader.setAccessible(true);
        loadModule.setAccessible(true);
        ClassLoader loader = (ClassLoader) applicationLoader.invoke(null);
        ModuleLayer layer = ModuleLayer.defineModules(configuration, List.of(ModuleLayer.boot()), name -> loader).layer();
        for (var module : configuration.modules()) {
            loadModule.invoke(loader, module.reference());
        }
        return layer;
    }

    private static Module module(ModuleLayer layer, String name) throws IOException {
        return layer.findModule(name).orElseThrow(() -> new IOException("Missing Forge launch module " + name));
    }

    static String[] gameArguments(List<String> official, String[] supplied) {
        List<String> arguments = new ArrayList<>(official);
        arguments.addAll(Arrays.asList(supplied));
        if (arguments.stream().noneMatch(value -> value.equals("nogui") || value.equals("--nogui"))) {
            arguments.add("nogui");
        }
        return arguments.toArray(String[]::new);
    }

    static Arguments parse(Path file) throws IOException {
        List<Path> modulePath = new ArrayList<>();
        List<Access> access = new ArrayList<>();
        Map<String, String> properties = new LinkedHashMap<>();
        List<String> arguments = new ArrayList<>();
        boolean allModulePath = false;
        String main = null;
        for (String raw : Files.readAllLines(file)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (main != null) {
                arguments.addAll(List.of(line.split("\\s+")));
            } else if (line.startsWith("-p ")) {
                if (!modulePath.isEmpty()) throw new IOException("Duplicate Forge module path in " + file);
                for (String entry : line.substring(3).split(Pattern.quote(File.pathSeparator), -1)) {
                    if (entry.isBlank()) throw new IOException("Empty Forge module path in " + file);
                    modulePath.add(Path.of(entry));
                }
            } else if (line.equals("--add-modules ALL-MODULE-PATH")) {
                if (allModulePath) throw new IOException("Duplicate Forge module roots in " + file);
                allModulePath = true;
                // Every installed module-path entry is a resolution root below.
            } else if (line.startsWith("--add-opens ") || line.startsWith("--add-exports ")) {
                String value = line.substring(line.indexOf(' ') + 1);
                String[] parts = value.split("[/=]", -1);
                if (parts.length != 3 || Arrays.stream(parts).anyMatch(String::isBlank)) {
                    throw new IOException("Invalid Forge module access " + line);
                }
                access.add(new Access(line.startsWith("--add-opens "), parts[0], parts[1], parts[2]));
            } else if (line.startsWith("-D")) {
                int separator = line.indexOf('=', 2);
                if (separator <= 2 || properties.putIfAbsent(line.substring(2, separator), line.substring(separator + 1)) != null) {
                    throw new IOException("Invalid or duplicate Forge property " + line);
                }
            } else if (line.startsWith("-")) {
                throw new IOException("Unsupported in-process Forge launch argument " + line + " in " + file);
            } else {
                main = line;
            }
        }
        if (modulePath.isEmpty() || !allModulePath || main == null || main.chars().anyMatch(Character::isWhitespace)) {
            throw new IOException("Missing or invalid Forge module path, roots, or main class in " + file);
        }
        return new Arguments(List.copyOf(modulePath), List.copyOf(access), Map.copyOf(properties), main, List.copyOf(arguments));
    }

    record Arguments(List<Path> modulePath, List<Access> access, Map<String, String> properties,
                     String mainClass, List<String> arguments) { }

    record Access(boolean open, String source, String packageName, String target) { }
}
