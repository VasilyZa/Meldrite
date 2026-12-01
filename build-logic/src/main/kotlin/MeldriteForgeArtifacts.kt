import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.LocalDateTime
import java.util.HexFormat
import java.util.zip.Adler32
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Normalizes only locally generated AT outputs. Upstream artifacts retain their original verification. */
internal fun normalizeMeldriteForgeArtifacts(
    repository: File,
    minecraftVersion: String,
    mcpVersion: String,
    forgeVersion: String
) {
    val client = repository.resolve("net/minecraft/client-extra/$mcpVersion/client-extra-$mcpVersion.jar")
    val forge = repository.resolve(
        "net/minecraftforge/forge/$minecraftVersion-$forgeVersion/forge-$minecraftVersion-$forgeVersion.jar"
    )
    for (jar in listOf(client, forge)) {
        check(jar.isFile) { "Mavenizer did not publish expected generated artifact $jar" }
        normalizeForgeJar(jar)
        val hashes = forgeArtifactHashes(jar)
        writeForgeArtifactHashes(jar, hashes)

        // Mavenizer publishes file hashes inside both variants and module metadata.
        // Its *.cache files describe raw inputs and must keep those original input hashes.
        val variants = File("$jar.variants")
        if (variants.isFile) normalizeForgeMetadata(variants, jar, hashes)
        val module = jar.resolveSibling("${jar.nameWithoutExtension}.module")
        if (module.isFile) normalizeForgeMetadata(module, jar, hashes)
    }
}

private fun normalizeForgeJar(jar: File) {
    replaceForgeArtifact(jar) { staged ->
        ZipFile(jar).use { input ->
            val entries = input.entries().asSequence().toList().sortedWith(
                compareBy<ZipEntry> {
                    when (it.name) {
                        "META-INF/" -> 0
                        "META-INF/MANIFEST.MF" -> 1
                        else -> 2
                    }
                }.thenBy { it.name }
            )
            ZipOutputStream(staged.outputStream().buffered()).use { output ->
                for (source in entries) {
                    val entry = ZipEntry(source.name)
                    entry.setTimeLocal(LocalDateTime.of(1980, 2, 1, 0, 0))
                    // STORED also removes JDK/zlib-version-dependent compression bytes.
                    entry.method = ZipEntry.STORED
                    entry.size = source.size
                    entry.compressedSize = source.size
                    entry.crc = source.crc
                    output.putNextEntry(entry)
                    input.getInputStream(source).use { it.copyTo(output) }
                    output.closeEntry()
                }
            }
        }
    }
}

private fun forgeArtifactHashes(file: File): Map<String, String> {
    val digests = mapOf(
        "sha512" to MessageDigest.getInstance("SHA-512"),
        "sha256" to MessageDigest.getInstance("SHA-256"),
        "sha1" to MessageDigest.getInstance("SHA-1"),
        "md5" to MessageDigest.getInstance("MD5")
    )
    val crc = CRC32()
    val adler = Adler32()
    file.inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        var length = input.read(buffer)
        while (length != -1) {
            for (digest in digests.values) digest.update(buffer, 0, length)
            crc.update(buffer, 0, length)
            adler.update(buffer, 0, length)
            length = input.read(buffer)
        }
    }
    val hashes = digests.mapValues { HexFormat.of().formatHex(it.value.digest()) }.toMutableMap()
    hashes["crc32"] = crc.value.toString(16).padStart(8, '0')
    // Mavenizer's sidecar extension is spelled "alder32".
    hashes["alder32"] = adler.value.toString(16).padStart(8, '0')
    return hashes
}

private fun writeForgeArtifactHashes(file: File, hashes: Map<String, String>) {
    for ((extension, hash) in hashes) {
        replaceForgeArtifact(File("$file.$extension")) { it.writeText(hash, Charsets.UTF_8) }
    }
}

private fun normalizeForgeMetadata(metadata: File, jar: File, hashes: Map<String, String>) {
    val content = canonicalForgeMetadata(JsonSlurper().parse(metadata, "UTF-8"), jar, hashes)
    replaceForgeArtifact(metadata) {
        it.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(content)) + "\n", Charsets.UTF_8)
    }
    writeForgeArtifactHashes(metadata, forgeArtifactHashes(metadata))
}

private fun canonicalForgeMetadata(value: Any?, jar: File, hashes: Map<String, String>): Any? = when (value) {
    is Map<*, *> -> {
        val fields = value.entries.associate { (key, child) ->
            key as String to canonicalForgeMetadata(child, jar, hashes)
        // Gradle requires formatVersion to be the first field in module metadata.
        }.toSortedMap(compareBy<String> { it != "formatVersion" }.thenBy { it })
        if (fields["name"] == jar.name && fields["url"] == jar.name) {
            fields["size"] = jar.length()
            for (key in listOf("sha512", "sha256", "sha1", "md5")) fields[key] = hashes.getValue(key)
        }
        val variants = fields["variants"] as? List<*>
        if (variants != null) fields["variants"] = variants.sortedBy { (it as Map<*, *>)["name"] as String }
        fields
    }
    is List<*> -> value.map { canonicalForgeMetadata(it, jar, hashes) }
    else -> value
}

private fun replaceForgeArtifact(target: File, write: (File) -> Unit) {
    val staged = Files.createTempFile(target.parentFile.toPath(), ".meldrite-", ".tmp")
    try {
        write(staged.toFile())
        if (!target.isFile || Files.mismatch(staged, target.toPath()) != -1L) {
            try {
                Files.move(staged, target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (problem: AtomicMoveNotSupportedException) {
                Files.move(staged, target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    } finally {
        Files.deleteIfExists(staged)
    }
}
