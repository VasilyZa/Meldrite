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
import java.util.zip.GZIPInputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/** Normalizes locally generated archives and mappings before dependency verification. */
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
    val mappings = repository.resolve("net/minecraft/mappings_official/$mcpVersion")
    val artifacts = listOf(
        client,
        forge,
        forge.resolveSibling("${forge.nameWithoutExtension}-sources.jar"),
        forge.resolveSibling("${forge.nameWithoutExtension}-metadata.zip"),
        mappings.resolve("mappings_official-$mcpVersion.zip"),
        mappings.resolve("mappings_official-$mcpVersion-map2obf.tsrg.gz"),
        mappings.resolve("mappings_official-$mcpVersion-map2srg.tsrg.gz")
    )
    for (artifact in artifacts) {
        check(artifact.isFile) { "Mavenizer did not publish expected generated artifact $artifact" }
        if (artifact.extension == "gz") normalizeForgeMappings(artifact) else normalizeForgeArchive(artifact)
        val hashes = forgeArtifactHashes(artifact)
        writeForgeArtifactHashes(artifact, hashes)

        // Mavenizer publishes file hashes inside both variants and module metadata.
        // Its *.cache files describe raw inputs and must keep those original input hashes.
        val variants = File("$artifact.variants")
        if (variants.isFile) normalizeForgeMetadata(variants, artifact, hashes)
        // Classifiers share the module metadata named after the artifact id and version.
        val versionDirectory = artifact.parentFile
        val module = versionDirectory.resolve("${versionDirectory.parentFile.name}-${versionDirectory.name}.module")
        if (module.isFile) normalizeForgeMetadata(module, artifact, hashes)
    }
}

private fun normalizeForgeMappings(mappings: File) {
    replaceForgeArtifact(mappings) { staged ->
        GZIPInputStream(mappings.inputStream().buffered()).use { input ->
            staged.outputStream().buffered().use { output ->
                // RFC 1952 header with no timestamp or optional fields.
                output.write(byteArrayOf(0x1f, 0x8b.toByte(), 8, 0, 0, 0, 0, 0, 0, 0xff.toByte()))
                val crc = CRC32()
                var size = 0L
                var block = input.readNBytes(65535)
                while (block.isNotEmpty()) {
                    // Fixed-size RFC 1951 stored blocks avoid native zlib differences.
                    val length = block.size
                    val complement = length xor 0xffff
                    output.write(0)
                    output.write(length)
                    output.write(length ushr 8)
                    output.write(complement)
                    output.write(complement ushr 8)
                    output.write(block)
                    crc.update(block)
                    size += length
                    block = input.readNBytes(65535)
                }
                // Finish with an empty final block, then the little-endian gzip trailer.
                output.write(byteArrayOf(1, 0, 0, 0xff.toByte(), 0xff.toByte()))
                for (value in listOf(crc.value, size)) {
                    for (shift in 0..24 step 8) output.write((value ushr shift).toInt())
                }
            }
        }
    }
}

private fun normalizeForgeArchive(jar: File) {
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
