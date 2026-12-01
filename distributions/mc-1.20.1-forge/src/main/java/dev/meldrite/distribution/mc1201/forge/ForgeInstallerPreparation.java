package dev.meldrite.distribution.mc1201.forge;

import dev.meldrite.bootstrap.DependencyInstaller;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Prepares verified official inputs before running Forge's processors in the current JVM. */
final class ForgeInstallerPreparation {
    private ForgeInstallerPreparation() { }

    static Path prepare(Path directory, Path installer, Path log) throws Exception {
        record(log, "Installer Java: " + ServerLauncher.javaExecutable() + ", version=" + Runtime.version());
        Properties downloads = ServerLauncher.resourceProperties("forge-install.properties");
        int count = Integer.parseInt(ServerLauncher.required(downloads, "count"));
        var pool = Executors.newFixedThreadPool(Math.max(1, Math.min(8, count)), task -> {
            Thread thread = new Thread(task, "meldrite-forge-download");
            thread.setDaemon(true);
            return thread;
        });
        List<Future<?>> pending = new ArrayList<>();
        try (ZipFile archive = new ZipFile(installer.toFile())) {
            try {
                for (int index = 0; index < count; index++) {
                    String prefix = index + ".";
                    pending.add(pool.submit(() -> {
                        prepareArtifact(directory, archive, downloads, prefix, log);
                        return null;
                    }));
                }
                for (Future<?> future : pending) {
                    try {
                        future.get();
                    } catch (ExecutionException failure) {
                        if (failure.getCause() instanceof Exception cause) throw cause;
                        throw new IOException("Forge installation input preparation failed", failure.getCause());
                    }
                }
            } finally {
                for (Future<?> future : pending) future.cancel(true);
                pool.shutdownNow();
                if (!pool.awaitTermination(40, TimeUnit.SECONDS)) {
                    throw new IOException("Forge input preparation workers failed to stop. See " + log);
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw interrupted;
        } finally {
            pool.shutdownNow();
        }
        Path prepared = directory.getParent().resolve("installer-prepared.jar");
        Path temporary = Files.createTempFile(prepared.getParent(), "installer-", ".jar");
        try {
            try (ZipFile source = new ZipFile(installer.toFile());
                 ZipOutputStream output = new ZipOutputStream(Files.newOutputStream(temporary))) {
                var entries = source.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    String name = entry.getName();
                    String upper = name.toUpperCase(Locale.ROOT);
                    if (upper.startsWith("META-INF/") && (upper.endsWith(".SF") || upper.endsWith(".RSA")
                            || upper.endsWith(".DSA") || upper.endsWith(".EC") || upper.startsWith("META-INF/SIG-"))) continue;
                    output.putNextEntry(new ZipEntry(name));
                    try (InputStream input = name.equals("install_profile.json")
                            ? ServerLauncher.resource("forge-install-profile.json") : source.getInputStream(entry)) {
                        input.transferTo(output);
                    }
                    output.closeEntry();
                }
            }
            ForgeInstallation.replace(temporary, prepared);
        } finally {
            Files.deleteIfExists(temporary);
        }
        record(log, "Prepared installer: " + prepared + ", SHA-256=" + ForgeInstallation.digest(prepared, "SHA-256"));
        return prepared;
    }

    private static void prepareArtifact(Path directory, ZipFile installer, Properties downloads, String prefix, Path log)
            throws Exception {
        String relative = ServerLauncher.required(downloads, prefix + "path");
        Path target = directory.resolve(relative).normalize();
        if (!relative.startsWith("libraries/") || !target.startsWith(directory.resolve("libraries"))
                || target.startsWith(directory.resolve("libraries/meldrite"))) {
            throw new IOException("Invalid Forge input path: " + relative);
        }
        String checksum = ServerLauncher.required(downloads, prefix + "sha1");
        long size = Long.parseLong(ServerLauncher.required(downloads, prefix + "size"));
        if (size < 0 || !checksum.matches("[0-9a-f]{40}")) throw new IOException("Invalid Forge input manifest: " + relative);
        if (valid(target, checksum, size)) return;
        Files.createDirectories(target.getParent());
        Path temporary = Files.createTempFile(target.getParent(), "download-", ".tmp");
        try {
            String resource = downloads.getProperty(prefix + "resource");
            if (resource != null) {
                ZipEntry entry = installer.getEntry(resource);
                if (entry == null) throw new IOException("Missing official installer library: " + resource);
                try (InputStream input = installer.getInputStream(entry)) {
                    Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
                }
                if (!valid(temporary, checksum, size)) throw new IOException("Official installer library checksum mismatch: " + resource);
                record(log, "Extracted and verified " + relative);
            } else {
                URI url = URI.create(ServerLauncher.required(downloads, prefix + "url"));
                IOException failure = new IOException("Cannot prepare Forge input " + relative + ". See " + log);
                boolean verified = false;
                for (int attempt = 0; attempt < 3; attempt++) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                    try {
                        record(log, "Downloading " + url);
                        DependencyInstaller.download(url, temporary, target.getFileName().toString(), size,
                                message -> record(log, message));
                        if (!valid(temporary, checksum, size)) throw new IOException("SHA-1/size mismatch: " + url);
                        verified = true;
                        break;
                    } catch (IOException problem) {
                        failure.addSuppressed(problem);
                        record(log, "Download failed: " + problem);
                    }
                }
                if (!verified) throw failure;
                record(log, "Downloaded and verified " + relative);
            }
            ForgeInstallation.replace(temporary, target);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static boolean valid(Path path, String checksum, long size) throws Exception {
        return Files.isRegularFile(path) && Files.size(path) == size
                && ForgeInstallation.digest(path, "SHA-1").equals(checksum);
    }

    static void record(Path log, String message) {
        synchronized (log) {
            try {
                Files.createDirectories(log.getParent());
                Files.writeString(log, "[Meldrite Installer] " + message + System.lineSeparator(),
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (IOException failure) {
                throw new UncheckedIOException("Cannot write Forge installer log: " + log, failure);
            }
        }
    }
}
