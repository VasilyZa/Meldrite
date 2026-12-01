package dev.meldrite.distribution.mc1201.forge;

import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Properties;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Fixed entry names, lengths and SHA-256 hashes independent of the host ZIP compressor. */
final class ForgeJarContents {
    private ForgeJarContents() { }

    static void verify(Path path, Properties expected, String prefix) throws Exception {
        int count = Integer.parseInt(ServerLauncher.required(expected, prefix + "entries"));
        long size = Long.parseLong(ServerLauncher.required(expected, prefix + "uncompressedSize"));
        String checksum = ServerLauncher.required(expected, prefix + "contentSha256");
        if (count < 1 || size < 0 || !checksum.matches("[0-9a-f]{64}")) {
            throw new IOException("Invalid generated Forge JAR manifest: " + path);
        }
        MessageDigest contents = MessageDigest.getInstance("SHA-256");
        try (ZipFile archive = new ZipFile(path.toFile());
             DataOutputStream output = new DataOutputStream(new DigestOutputStream(OutputStream.nullOutputStream(), contents))) {
            if (archive.size() != count) throw new IOException("Generated Forge JAR entry count mismatch: " + path);
            output.write("Meldrite ZIP contents 1\0".getBytes(StandardCharsets.UTF_8));
            output.writeInt(count);
            var names = new HashSet<String>();
            long total = 0;
            byte[] buffer = new byte[8192];
            for (ZipEntry entry : archive.stream().sorted(Comparator.comparing(ZipEntry::getName)).toList()) {
                if (!names.add(entry.getName()) || entry.getSize() < 0 || entry.getSize() > size - total) {
                    throw new IOException("Invalid generated Forge JAR entry: " + path + "!/" + entry.getName());
                }
                byte[] name = entry.getName().getBytes(StandardCharsets.UTF_8);
                output.writeInt(name.length);
                output.write(name);
                output.writeLong(entry.getSize());
                MessageDigest digest = MessageDigest.getInstance("SHA-256");
                CRC32 crc = new CRC32();
                long received = 0;
                try (var input = archive.getInputStream(entry)) {
                    int length;
                    while ((length = input.read(buffer)) != -1) {
                        received += length;
                        if (received > entry.getSize()) throw new IOException("Generated Forge JAR entry exceeds size: " + path);
                        digest.update(buffer, 0, length);
                        crc.update(buffer, 0, length);
                    }
                }
                if (received != entry.getSize() || crc.getValue() != entry.getCrc()) {
                    throw new IOException("Generated Forge JAR entry checksum mismatch: " + path + "!/" + entry.getName());
                }
                output.write(digest.digest());
                total += received;
            }
            if (total != size) throw new IOException("Generated Forge JAR uncompressed size mismatch: " + path);
        }
        if (!HexFormat.of().formatHex(contents.digest()).equals(checksum)) {
            throw new IOException("Generated Forge JAR content checksum mismatch: " + path);
        }
    }
}
