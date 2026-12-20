package dev.meldrite.distribution.mc1201.forge;

import dev.meldrite.bootstrap.DependencyInstaller;
import dev.meldrite.bootstrap.LauncherConsole;
import dev.meldrite.bootstrap.NativeRuntimeOptions;
import dev.meldrite.bootstrap.RuntimeAgent;

import java.io.IOException;
import java.io.InputStream;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/** Portable launcher binding Meldrite's runtime dependencies to Forge's module layers. */
public final class ServerLauncher {
    // Keep the channel reachable after Forge hands off to the server thread. The OS releases the lock at process exit.
    private static FileLock runningServerLock;

    private ServerLauncher() { }

    public static void main(String[] arguments) throws Throwable {
        LauncherConsole.configureOptions(arguments);
        // InetAddress may read this Forge default during dependency preparation on a fresh installation.
        System.getProperties().putIfAbsent("java.net.preferIPv6Addresses", "system");
        RuntimeAgent.require();
        Properties bundle = resourceProperties("bundle.properties");
        verifyIdentity(bundle);
        Path directory = Path.of("").toAbsolutePath().normalize();
        arguments = NativeRuntimeOptions.configure(arguments, directory);
        Path cache = directory.resolve("libraries/meldrite/forge/" + required(bundle, "minecraftVersion")
                + "-" + required(bundle, "loaderVersion"));
        Files.createDirectories(cache);
        FileChannel channel = FileChannel.open(cache.resolve("launcher.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        try {
            FileLock lock = channel.tryLock();
            if (lock == null) throw new IOException("A Meldrite Forge launcher is already using " + directory);
            ForgeInstallation.progress("正在准备 Forge 依赖...", "Preparing Forge dependencies...");
            Path bootstrapLog = directory.resolve("logs/forge-bootstrap.log");
            List<Path> artifacts = DependencyInstaller.install(bundle, directory,
                    message -> ForgeInstallerPreparation.record(bootstrapLog, message));
            int installer = Integer.parseInt(required(bundle, "installer"));
            int mod = Integer.parseInt(required(bundle, "mod"));
            var installation = new ForgeInstallation(directory, required(bundle, "minecraftVersion"),
                    required(bundle, "loaderVersion"), required(bundle, installer + ".sha256"));
            Path forgeArguments = installation.prepare(artifacts.get(installer));
            Map<String, String> replacements = new LinkedHashMap<>();
            List<String> additions = new ArrayList<>();
            List<String> bootModules = new ArrayList<>();
            for (int index = 0; index < artifacts.size(); index++) {
                if (!Boolean.parseBoolean(bundle.getProperty(index + ".launch"))) continue;
                String path = required(bundle, index + ".path");
                if (Boolean.parseBoolean(bundle.getProperty(index + ".bootModule"))) bootModules.add(path);
                String previous = bundle.getProperty(index + ".replaces");
                if (previous == null) additions.add(path);
                else replacements.put(previous, path);
            }
            Path launchArguments = prepareLaunchArguments(forgeArguments, cache.resolve("launch_args.txt"),
                    replacements, additions, bootModules);
            Path logging;
            try (InputStream input = resource("log4j2.xml")) {
                String configured = LauncherConsole.applyEarlyLog4jConsolePattern(
                        new String(input.readAllBytes(), StandardCharsets.UTF_8),
                        LauncherConsole.isAnsiEnabled(),
                        LauncherConsole.isUtf8());
                logging = publish(cache.resolve("log4j2.xml"), configured);
            }
            installMod(artifacts.get(mod), directory.resolve("mods/meldrite.jar"));
            Files.createDirectories(directory.resolve("plugins"));
            NativeRuntimeOptions.warmupServerJars(directory, List.of(artifacts.get(mod)));
            System.setProperty("log4j.configurationFile", logging.toUri().toString());
            // TerminalConsoleAppender may still be referenced by a custom configuration or Mod.
            // Meldrite's own terminal reads meldrite.console.jline independently.
            System.setProperty("terminal.jline", "false");
            LauncherConsole.info("Meldrite", "Starting Meldrite " + required(bundle, "meldriteVersion")
                    + " [" + required(bundle, "target") + "] with Forge " + required(bundle, "loaderVersion"));
            Path bootstrap = artifacts.get(Integer.parseInt(required(bundle, "bootstrap")));
            ForgeModuleLaunch.launch(launchArguments, bootstrap, arguments);
            runningServerLock = lock;
        } catch (Throwable failure) {
            try {
                channel.close();
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    static Path prepareLaunchArguments(Path officialArguments, Path destination,
            Map<String, String> replacements, List<String> additions, List<String> bootModules) throws IOException {
        String arguments = Files.readString(officialArguments);
        String prefix = "-DlegacyClassPath=";
        int start = arguments.indexOf(prefix);
        if (start < 0 || start != arguments.lastIndexOf(prefix)) {
            throw new IOException("Expected one official legacy classpath in " + officialArguments);
        }
        start += prefix.length();
        int end = arguments.indexOf('\n', start);
        if (end < 0) end = arguments.length();
        if (end > start && arguments.charAt(end - 1) == '\r') end--;
        String classpath = arguments.substring(start, end);
        String separator = officialArguments.getFileName().toString().equals("win_args.txt") ? ";" : ":";
        List<String> entries = new ArrayList<>(List.of(classpath.split(java.util.regex.Pattern.quote(separator), -1)));
        for (var replacement : replacements.entrySet()) {
            int index = entries.indexOf(replacement.getKey());
            if (index < 0 || index != entries.lastIndexOf(replacement.getKey())) {
                throw new IOException("Expected one official runtime classpath entry " + replacement.getKey()
                        + " in " + officialArguments);
            }
            entries.set(index, replacement.getValue());
        }
        entries.addAll(additions);
        String prepared = arguments.substring(0, start) + String.join(separator, entries) + arguments.substring(end);
        if (!bootModules.isEmpty()) {
            // SecureJarHandler 2.1.10 mistakes JLine's nested provider resources for JPMS services.
            // The JDK module finder preserves them. Keep JNA in the same parent layer as its JLine provider.
            List<String> modules = new ArrayList<>(bootModules);
            for (String entry : entries) {
                if (entry.startsWith("libraries/net/java/dev/jna/")) modules.add(entry);
            }
            prepared = appendLaunchValue(prepared, "-p ", String.join(separator, modules), separator);
            String ignored = modules.stream().map(path -> path.substring(path.lastIndexOf('/') + 1))
                    .collect(java.util.stream.Collectors.joining(","));
            prepared = appendLaunchValue(prepared, "-DignoreList=", ignored, ",");
        }
        return publish(destination, prepared);
    }

    private static String appendLaunchValue(String arguments, String prefix, String addition, String separator) throws IOException {
        var matcher = java.util.regex.Pattern.compile("(?m)^" + java.util.regex.Pattern.quote(prefix) + "[^\\r\\n]+")
                .matcher(arguments);
        if (!matcher.find()) throw new IOException("Missing official launch argument " + prefix);
        int start = matcher.start();
        int end = matcher.end();
        String expanded = matcher.group() + separator + addition;
        if (matcher.find()) throw new IOException("Duplicate official launch argument " + prefix);
        return arguments.substring(0, start) + expanded + arguments.substring(end);
    }

    private static Path publish(Path destination, String prepared) throws IOException {
        if (Files.isRegularFile(destination) && prepared.equals(Files.readString(destination))) return destination;
        Files.createDirectories(destination.getParent());
        Path temporary = Files.createTempFile(destination.getParent(), "prepare-", ".tmp");
        try {
            Files.writeString(temporary, prepared);
            ForgeInstallation.replace(temporary, destination);
        } finally {
            Files.deleteIfExists(temporary);
        }
        return destination;
    }

    private static void verifyIdentity(Properties bundle) throws IOException {
        if (!"1.20.1-forge".equals(required(bundle, "target")) || !"forge".equals(required(bundle, "loader"))
                || !"1.20.1".equals(required(bundle, "minecraftVersion"))
                || !"47.4.29".equals(required(bundle, "loaderVersion"))
                || !"paper-1.20.1".equals(required(bundle, "profile"))) {
            throw new IOException("Meldrite Forge distribution identity mismatch");
        }
        int requiredJava = Integer.parseInt(required(bundle, "javaFeature"));
        if (Runtime.version().feature() < requiredJava) throw new IOException("Requires Java " + requiredJava + " or newer");
    }

    private static void installMod(Path source, Path target) throws Exception {
        if (Files.isRegularFile(target) && ForgeInstallation.digest(source, "SHA-256")
                .equals(ForgeInstallation.digest(target, "SHA-256"))) return;
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "meldrite-", ".tmp");
        try {
            Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
            ForgeInstallation.replace(temporary, target);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static int run(List<String> command, Path directory, Path log) throws IOException, InterruptedException {
        return run(new ProcessBuilder(command).directory(directory.toFile()).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile())));
    }

    private static int run(ProcessBuilder builder) throws IOException, InterruptedException {
        Process child = builder.start();
        Thread shutdown = new Thread(() -> {
            child.destroy();
            try {
                child.waitFor();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }, "meldrite-forge-shutdown");
        Runtime.getRuntime().addShutdownHook(shutdown);
        try {
            if (builder.redirectInput() == ProcessBuilder.Redirect.PIPE) child.getOutputStream().close();
            return child.waitFor();
        } catch (IOException failure) {
            child.destroy();
            throw failure;
        } catch (InterruptedException interrupted) {
            child.destroy();
            Thread.currentThread().interrupt();
            throw interrupted;
        } finally {
            Runtime.getRuntime().removeShutdownHook(shutdown);
        }
    }

    static boolean isWindows() { return System.getProperty("os.name").toLowerCase(Locale.ROOT).startsWith("windows"); }

    static String javaExecutable() {
        return Path.of(System.getProperty("java.home"), "bin", isWindows() ? "java.exe" : "java").toString();
    }

    static InputStream resource(String name) throws IOException {
        InputStream input = ServerLauncher.class.getResourceAsStream("/META-INF/meldrite/" + name);
        if (input == null) throw new IOException("Missing bundled resource: " + name);
        return input;
    }

    static Properties resourceProperties(String name) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = resource(name)) { properties.load(input); }
        return properties;
    }

    static String required(Properties properties, String key) throws IOException {
        String value = properties.getProperty(key);
        if (value == null || value.isBlank()) throw new IOException("Missing bundled setting: " + key);
        return value;
    }
}
