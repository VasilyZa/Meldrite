package dev.meldrite.distribution.mc1201;

import dev.meldrite.bootstrap.DependencyInstaller;
import dev.meldrite.bootstrap.LauncherConsole;
import dev.meldrite.bootstrap.NativeRuntimeOptions;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.stream.Collectors;

/** Installs locked dependencies and starts the unmodified Fabric server launcher. */
public final class ServerLauncher {
    private ServerLauncher() {}

    public static void main(String[] args) throws Exception {
        LauncherConsole.configureOptions(args);
        Properties bundle = new Properties();
        try (InputStream input = resource("META-INF/meldrite/bundle.properties")) {
            bundle.load(input);
        }
        if (!"1.20.1-fabric".equals(required(bundle, "target"))
                || !"1.20.1".equals(required(bundle, "minecraftVersion"))
                || !"fabric".equals(required(bundle, "loader"))
                || !"paper-1.20.1".equals(required(bundle, "profile"))) {
            throw new IllegalStateException("DISTRIBUTION_MISMATCH: expected 1.20.1-fabric with paper-1.20.1");
        }
        int requiredJava = Integer.parseInt(required(bundle, "javaFeature"));
        if (Runtime.version().feature() < requiredJava) {
            throw new IllegalStateException("Meldrite requires Java " + requiredJava + " or newer");
        }
        Path directory = Path.of("").toAbsolutePath().normalize();
        String[] configuredArguments = NativeRuntimeOptions.configure(args, directory);
        List<Path> artifacts = DependencyInstaller.install(bundle, directory);
        Files.createDirectories(directory.resolve("mods"));
        Files.createDirectories(directory.resolve("plugins"));
        NativeRuntimeOptions.warmupServerJars(directory, select(bundle, "mods", artifacts));

        System.setProperty("fabric.gameJarPath", artifacts.get(Integer.parseInt(required(bundle, "minecraft"))).toString());
        String mods = joinPaths(select(bundle, "mods", artifacts));
        String additionalMods = System.getProperty("fabric.addMods", "");
        if (!additionalMods.isBlank()) mods += File.pathSeparator + additionalMods;
        System.setProperty("fabric.addMods", mods);
        var classpath = select(bundle, "classpath", artifacts);
        classpath = RuntimeClasspath.install(classpath);
        LauncherConsole.installFabricLog4jConfig(directory);
        // Fabric's discovery reads this property as well as the actual class loader.
        System.setProperty("java.class.path", joinPaths(classpath));
        Thread.currentThread().setContextClassLoader(ClassLoader.getSystemClassLoader());
        List<String> arguments = new ArrayList<>(Arrays.asList(configuredArguments));
        if (Arrays.stream(configuredArguments).noneMatch(arg -> arg.equals("nogui") || arg.equals("--nogui"))) {
            arguments.add("nogui");
        }
        LauncherConsole.info("Meldrite", "Starting Meldrite " + required(bundle, "meldriteVersion")
                + " [" + required(bundle, "target") + "] with Fabric Loader " + required(bundle, "loaderVersion"));
        try {
            Class.forName(required(bundle, "mainClass"), true, ClassLoader.getSystemClassLoader())
                    .getMethod("main", String[].class).invoke(null, (Object) arguments.toArray(String[]::new));
        } catch (InvocationTargetException failure) {
            var cause = failure.getCause();
            if (cause instanceof Exception exception) throw exception;
            if (cause instanceof Error error) throw error;
            throw new RuntimeException("Fabric launcher failed", cause);
        }
    }

    private static InputStream resource(String name) throws IOException {
        InputStream input = ServerLauncher.class.getClassLoader().getResourceAsStream(name);
        if (input == null) throw new IOException("Missing bundled resource: " + name);
        return input;
    }

    static String required(Properties properties, String key) throws IOException {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) throw new IOException("Missing bundled setting: " + key);
        return value;
    }

    private static List<Path> select(Properties bundle, String key, List<Path> artifacts) throws IOException {
        List<Path> result = new ArrayList<>();
        for (String index : required(bundle, key).split(",")) result.add(artifacts.get(Integer.parseInt(index)));
        return result;
    }

    private static String joinPaths(List<Path> paths) {
        return paths.stream().map(Path::toString).collect(Collectors.joining(File.pathSeparator));
    }
}
