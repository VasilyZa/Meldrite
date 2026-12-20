package dev.meldrite.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Parses launcher-only performance switches before Loader and server classes are loaded. */
public final class NativeRuntimeOptions {
    private static final String ENABLED_PROPERTY = "meldrite.rust.performance.enabled";
    private static final String LIBRARY_PROPERTY = "meldrite.rust.map.library";

    private NativeRuntimeOptions() { }

    /**
     * Enables the bundled Rust backend only when the user explicitly asks for it.
     * The switch is removed before arguments are passed to Minecraft.
     */
    public static String[] configure(String[] arguments, Path serverDirectory) throws IOException {
        boolean enabled = false;
        List<String> forwarded = new ArrayList<>(arguments.length);
        for (String argument : arguments) {
            if ("-rustperformance".equalsIgnoreCase(argument)) {
                enabled = true;
            } else {
                forwarded.add(argument);
            }
        }
        if (!enabled) {
            System.setProperty(ENABLED_PROPERTY, "false");
            return forwarded.toArray(String[]::new);
        }

        System.setProperty(ENABLED_PROPERTY, "true");
        String configured = System.getProperty(LIBRARY_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            Path path = absolute(configured);
            if (!Files.isRegularFile(path)) {
                throw new IOException("-rustperformance library does not exist: " + path);
            }
            System.setProperty(LIBRARY_PROPERTY, path.toString());
            LauncherConsole.info("Meldrite", "Rust performance backend enabled: " + path);
            return forwarded.toArray(String[]::new);
        }

        String platform = platform();
        Path local = serverDirectory.resolve("native").resolve(fileName(platform));
        if (!Files.isRegularFile(local)) {
            local = serverDirectory.resolve("libraries/meldrite/native").resolve(fileName(platform));
        }
        if (!Files.isRegularFile(local)) {
            local = extractBundled(platform, serverDirectory);
        }
        if (local == null || !Files.isRegularFile(local)) {
            throw new IOException("-rustperformance has no bundled Rust library for " + platform
                    + "; expected native/" + fileName(platform));
        }
        local = local.toAbsolutePath().normalize();
        System.setProperty(LIBRARY_PROPERTY, local.toString());
        LauncherConsole.info("Meldrite", "Rust performance backend enabled: " + local);
        return forwarded.toArray(String[]::new);
    }

    /**
     * Warms selected Mod/Plugin JARs into the OS page cache before the JVM Loader
     * defines their classes. Rust only reads immutable bytes; JVM class loading and
     * all Java callbacks remain on the normal Java path for JAR compatibility.
     */
    public static void warmupServerJars(Path serverDirectory, List<Path> additional) {
        if (!Boolean.getBoolean(ENABLED_PROPERTY)) return;
        try {
            String configured = System.getProperty(LIBRARY_PROPERTY);
            if (configured == null || configured.isBlank()) return;
            Path library = absolute(configured);
            if (!Files.isRegularFile(library)) return;
            Set<Path> candidates = new LinkedHashSet<>();
            if (additional != null) {
                additional.stream().filter(NativeRuntimeOptions::isJar)
                        .map(path -> path.toAbsolutePath().normalize()).forEach(candidates::add);
            }
            addJarFiles(serverDirectory.resolve("mods"), candidates);
            addJarFiles(serverDirectory.resolve("plugins"), candidates);
            if (candidates.isEmpty()) return;
            System.load(library.toString());
            int warmed = nativeWarmup(candidates.stream().map(Path::toString).toArray(String[]::new));
            LauncherConsole.info("Meldrite", "Rust startup prefetch: " + warmed + "/" + candidates.size() + " JARs");
        } catch (IOException | InvalidPathException | LinkageError failure) {
            System.getLogger("Meldrite.NativeRuntimeOptions").log(
                    System.Logger.Level.WARNING,
                    "Rust startup prefetch unavailable; JVM will load Mod/Plugin JARs normally", failure);
        }
    }

    private static void addJarFiles(Path directory, Set<Path> output) throws IOException {
        if (!Files.isDirectory(directory)) return;
        try (var files = Files.list(directory)) {
            files.filter(NativeRuntimeOptions::isJar).sorted(Comparator.comparing(Path::toString))
                    .map(path -> path.toAbsolutePath().normalize()).forEach(output::add);
        }
    }

    private static boolean isJar(Path path) {
        return Files.isRegularFile(path) && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar");
    }

    private static Path extractBundled(String platform, Path serverDirectory) throws IOException {
        String resource = "META-INF/meldrite/native/" + platform + "/" + fileName(platform);
        try (InputStream input = NativeRuntimeOptions.class.getClassLoader().getResourceAsStream(resource)) {
            if (input == null) return null;
            Path target = serverDirectory.resolve("libraries/meldrite/native").resolve(fileName(platform)).normalize();
            Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(target.getParent(), "rust-", ".tmp");
            try {
                Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                try {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporary);
            }
            return target;
        }
    }

    private static Path absolute(String value) throws IOException {
        try {
            Path path = Path.of(value);
            if (!path.isAbsolute()) throw new IOException("Rust library path must be absolute: " + value);
            return path.normalize();
        } catch (InvalidPathException failure) {
            throw new IOException("Invalid Rust library path: " + value, failure);
        }
    }

    private static String platform() throws IOException {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        String normalizedArch = switch (arch) {
            case "amd64", "x86_64" -> "x86_64";
            case "aarch64", "arm64" -> "aarch64";
            default -> "";
        };
        if (normalizedArch.isEmpty()) throw new IOException("-rustperformance does not support " + os + "/" + arch);
        if (os.startsWith("windows")) return "windows-" + normalizedArch;
        if (os.equals("linux")) return "linux-" + normalizedArch;
        if (os.startsWith("mac")) return "macos-" + normalizedArch;
        throw new IOException("-rustperformance does not support " + os + "/" + arch);
    }

    private static String fileName(String platform) {
        if (platform.startsWith("windows")) return "meldrite_map_colors.dll";
        if (platform.startsWith("macos")) return "libmeldrite_map_colors.dylib";
        return "libmeldrite_map_colors.so";
    }

    private static native int nativeWarmup(String[] paths);
}
