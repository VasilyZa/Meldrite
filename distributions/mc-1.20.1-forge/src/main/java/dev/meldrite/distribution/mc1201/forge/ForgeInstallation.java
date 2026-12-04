package dev.meldrite.distribution.mc1201.forge;

import dev.meldrite.bootstrap.LauncherConsole;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipFile;

/** Official installation followed by a content-checked cache of its runtime files. */
final class ForgeInstallation {
    private static final List<String> DEFAULT_LAUNCH_FILES = List.of("run.sh", "run.bat", "user_jvm_args.txt");
    private final Path directory;
    private final Path forgeDirectory;
    private final Path inventory;
    private final String installerHash;

    ForgeInstallation(Path directory, String minecraftVersion, String forgeVersion, String installerHash) {
        this.directory = directory.toAbsolutePath().normalize();
        String version = minecraftVersion + "-" + forgeVersion;
        this.forgeDirectory = this.directory.resolve("libraries/net/minecraftforge/forge/" + version);
        this.inventory = this.directory.resolve("libraries/meldrite/forge/" + version + "/runtime.properties");
        this.installerHash = installerHash;
    }

    Path prepare(Path installer) throws Exception {
        if (validInventory()) {
            progress("Forge 运行库校验完成", "Verified Forge runtime cache");
        } else {
            Path logs = directory.resolve("logs");
            Files.createDirectories(logs);
            Path workingDirectory = Files.createTempDirectory(logs, "forge-install-");
            Path log = workingDirectory.resolve("installer.log");
            Path staging = inventory.getParent().resolve("installation");
            Files.createDirectories(staging);
            copyLibraries(directory, staging, false);
            progress("正在安装 FML...", "Installing FML...");
            int status;
            try {
                Path prepared = ForgeInstallerPreparation.prepare(staging, installer, log);
                status = ServerLauncher.run(List.of(ServerLauncher.javaExecutable(), "-Djava.awt.headless=true",
                        "-Djava.net.useSystemProxies=true", "-jar", prepared.toString(), "--installServer", staging.toString()),
                        workingDirectory, log);
            } catch (Exception failure) {
                throw new IOException("Forge installation failed. See " + log, failure);
            }
            if (status != 0) throw new IOException("Forge installer exited with status " + status + ". See " + log);
            progress("正在校验 Forge 运行库...", "Verifying Forge runtime libraries...");
            try {
                verifyOfficialArtifacts(staging);
                Files.deleteIfExists(inventory);
                copyLibraries(staging, directory, true);
                deleteInstallation(staging);
                writeInventory();
            } catch (Exception failure) {
                throw new IOException("Forge runtime verification failed. See " + log, failure);
            }
            progress("FML 安装完成", "FML installation complete");
        }
        removeDefaultLaunchFiles(installer);
        return forgeDirectory.resolve(ServerLauncher.isWindows() ? "win_args.txt" : "unix_args.txt");
    }

    private static void copyLibraries(Path source, Path target, boolean replaceExisting) throws IOException {
        Path libraries = source.resolve("libraries");
        if (!Files.isDirectory(libraries)) return;
        Files.walkFileTree(libraries, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path path, BasicFileAttributes attributes) {
                return path.equals(libraries.resolve("meldrite"))
                        ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) throws IOException {
                if (!Files.isRegularFile(path)) return FileVisitResult.CONTINUE;
                Path destination = target.resolve(source.relativize(path));
                if (!replaceExisting && Files.isRegularFile(destination)) return FileVisitResult.CONTINUE;
                Files.createDirectories(destination.getParent());
                Path temporary = Files.createTempFile(destination.getParent(), "forge-install-", ".tmp");
                try {
                    Files.copy(path, temporary, StandardCopyOption.REPLACE_EXISTING);
                    replace(temporary, destination);
                } finally {
                    Files.deleteIfExists(temporary);
                }
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void deleteInstallation(Path staging) throws IOException {
        Files.walkFileTree(staging, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path path, BasicFileAttributes attributes) throws IOException {
                Files.delete(path);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path path, IOException failure) throws IOException {
                if (failure != null) throw failure;
                Files.delete(path);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private void removeDefaultLaunchFiles(Path installer) throws IOException {
        List<Path> candidates = DEFAULT_LAUNCH_FILES.stream().map(directory::resolve)
                .filter(path -> Files.isRegularFile(path) && !Files.isSymbolicLink(path)).toList();
        if (candidates.isEmpty()) return;
        try (ZipFile archive = new ZipFile(installer.toFile())) {
            for (Path path : candidates) {
                var template = archive.getEntry("data/" + path.getFileName());
                if (template == null || Files.size(path) != template.getSize()) continue;
                try (InputStream input = archive.getInputStream(template)) {
                    if (Arrays.equals(input.readAllBytes(), Files.readAllBytes(path))) Files.delete(path);
                }
            }
        }
    }

    static void progress(String chinese, String english) {
        boolean useChinese = Locale.getDefault(Locale.Category.DISPLAY).getLanguage().equals("zh");
        LauncherConsole.info("Meldrite.Launcher", useChinese ? chinese : english);
    }

    private void verifyOfficialArtifacts(Path installationDirectory) throws Exception {
        Properties expected = ServerLauncher.resourceProperties("forge-runtime.properties");
        if (!"zip-entries-sha256-v1".equals(expected.getProperty("contentHashFormat"))) {
            throw new IOException("Unsupported generated Forge JAR checksum format");
        }
        int count = Integer.parseInt(ServerLauncher.required(expected, "count"));
        for (int index = 0; index < count; index++) {
            Path relative = directory.relativize(runtimePath(ServerLauncher.required(expected, index + ".path")));
            Path path = installationDirectory.resolve(relative);
            if (expected.containsKey(index + ".contentSha256")) {
                ForgeJarContents.verify(path, expected, index + ".");
                continue;
            }
            long size = Long.parseLong(ServerLauncher.required(expected, index + ".size"));
            if (!Files.isRegularFile(path) || (size >= 0 && Files.size(path) != size)
                    || !digest(path, "SHA-1").equals(ServerLauncher.required(expected, index + ".sha1"))) {
                throw new IOException("Official Forge artifact checksum mismatch: " + path);
            }
        }
        for (String name : List.of("unix_args.txt", "win_args.txt")) {
            try (InputStream input = ServerLauncher.resource(name)) {
                Path path = installationDirectory.resolve(directory.relativize(forgeDirectory)).resolve(name);
                if (!Arrays.equals(input.readAllBytes(), Files.readAllBytes(path))) {
                    throw new IOException("Official Forge launch arguments differ: " + name);
                }
            }
        }
    }

    boolean validInventory() throws Exception {
        if (!Files.isRegularFile(inventory)) return false;
        List<Path> requiredPaths = requiredRuntimePaths();
        Properties state = new Properties();
        try {
            try (InputStream input = Files.newInputStream(inventory)) {
                state.load(input);
            }
            if (!installerHash.equals(state.getProperty("installerSha256"))) return false;
            String countValue = state.getProperty("count", "");
            if (!countValue.matches("[1-9][0-9]{0,5}")) return false;
            int count = Integer.parseInt(countValue);
            Set<Path> recorded = new HashSet<>();
            for (int index = 0; index < count; index++) {
                String relative = state.getProperty(index + ".path", "");
                if (relative.isBlank()) return false;
                Path path = runtimePath(relative);
                String size = state.getProperty(index + ".size", "");
                if (!recorded.add(path) || !Files.isRegularFile(path) || !Long.toString(Files.size(path)).equals(size)
                        || !digest(path, "SHA-256").equals(state.getProperty(index + ".sha256"))) return false;
            }
            return recorded.containsAll(requiredPaths);
        } catch (IOException | IllegalArgumentException invalidCache) {
            progress("Forge 运行库缓存需要重新安装", "Forge runtime cache requires reinstallation");
            return false;
        }
    }

    void writeInventory() throws Exception {
        Set<Path> runtimeFiles = new TreeSet<>(requiredRuntimePaths());
        Path libraries = directory.resolve("libraries");
        try (var files = Files.walk(libraries)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> !path.startsWith(libraries.resolve("meldrite")))
                    .filter(path -> path.getFileName().toString().endsWith(".jar"))
                    .forEach(runtimeFiles::add);
        }
        List<Path> paths = new ArrayList<>(runtimeFiles);
        Properties state = new Properties();
        state.setProperty("installerSha256", installerHash);
        state.setProperty("count", Integer.toString(paths.size()));
        for (int index = 0; index < paths.size(); index++) {
            Path path = paths.get(index);
            state.setProperty(index + ".path", directory.relativize(path).toString().replace('\\', '/'));
            state.setProperty(index + ".size", Long.toString(Files.size(path)));
            state.setProperty(index + ".sha256", digest(path, "SHA-256"));
        }
        Files.createDirectories(inventory.getParent());
        Path temporary = Files.createTempFile(inventory.getParent(), "runtime-", ".tmp");
        try {
            try (OutputStream output = Files.newOutputStream(temporary)) {
                state.store(output, "Forge runtime checksums after a validated official installation");
            }
            replace(temporary, inventory);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private List<Path> requiredRuntimePaths() throws IOException {
        Properties expected = ServerLauncher.resourceProperties("forge-runtime.properties");
        int count = Integer.parseInt(ServerLauncher.required(expected, "count"));
        List<Path> paths = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            paths.add(runtimePath(ServerLauncher.required(expected, index + ".path")));
        }
        paths.add(forgeDirectory.resolve("unix_args.txt"));
        paths.add(forgeDirectory.resolve("win_args.txt"));
        return paths;
    }

    private Path runtimePath(String relative) throws IOException {
        Path path = directory.resolve(relative).normalize();
        if (!path.startsWith(directory.resolve("libraries")) || path.startsWith(directory.resolve("libraries/meldrite"))) {
            throw new IOException("Invalid Forge runtime path: " + relative);
        }
        return path;
    }

    static String digest(Path path, String algorithm) throws Exception {
        MessageDigest digest = MessageDigest.getInstance(algorithm);
        try (InputStream input = new DigestInputStream(Files.newInputStream(path), digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    static void replace(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
