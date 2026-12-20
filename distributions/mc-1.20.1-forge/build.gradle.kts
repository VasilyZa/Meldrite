import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.Properties
import java.util.jar.JarInputStream
import java.util.zip.ZipFile
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

plugins { id("meldrite.java") }

val target = checkNotNull(project.ownedMeldriteTarget)
val bootstrap = project(target.bootstrapProject)
evaluationDependsOn(bootstrap.path)
evaluationDependsOn(":bootstrap-common")
val rustNativeLibraries = mapOf(
    "windows-x86_64" to rootProject.file("build/rust-map-colors/x86_64-pc-windows-msvc/meldrite_map_colors.dll"),
    "windows-aarch64" to rootProject.file("build/rust-map-colors/aarch64-pc-windows-msvc/meldrite_map_colors.dll"),
    "linux-x86_64" to rootProject.file("build/rust-map-colors/x86_64-unknown-linux-gnu/libmeldrite_map_colors.so"),
    "linux-aarch64" to rootProject.file("build/rust-map-colors/aarch64-unknown-linux-gnu/libmeldrite_map_colors.so"),
    "macos-x86_64" to rootProject.file("build/rust-map-colors/x86_64-apple-darwin/libmeldrite_map_colors.dylib"),
    "macos-aarch64" to rootProject.file("build/rust-map-colors/aarch64-apple-darwin/libmeldrite_map_colors.dylib")
)

val forgeInstaller by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
repositories { maven("https://maven.minecraftforge.net/") }
dependencies {
    compileOnly(project(":bootstrap-common")) { isTransitive = false }
    testImplementation(project(":bootstrap-common")) { isTransitive = false }
    forgeInstaller("net.minecraftforge:forge:${target.minecraftVersion}-${libs.versions.forge1201.get()}:installer@jar")
}

fun checksum(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buffer = ByteArray(8192)
        var count = input.read(buffer)
        while (count >= 0) {
            if (count > 0) digest.update(buffer, 0, count)
            count = input.read(buffer)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
}

val packageMod by tasks.registering(Copy::class) {
    from(bootstrap.tasks.named("renameJar"))
    into(layout.buildDirectory.dir("mods"))
    rename { "meldrite.jar" }
}

val forgeBootstrapJar by tasks.registering(Jar::class) {
    from(bootstrap.tasks.named<JavaCompile>("compileJava").flatMap { it.destinationDirectory }) {
        include("dev/meldrite/v1201/forge/launch/**")
    }
    destinationDirectory.set(layout.buildDirectory.dir("forge-bootstrap"))
    archiveFileName.set("forge-bootstrap.jar")
    manifest.attributes["Automatic-Module-Name"] = "dev.meldrite.forge.launch"
}

val consoleLockFile = rootProject.file("contracts/locks/console-3.25.1.lock.json")
val consoleLock = JsonSlurper().parse(consoleLockFile) as Map<*, *>
val consoleJars = (consoleLock["artifacts"] as List<*>).map { entry ->
    val artifact = entry as Map<*, *>
    val module = artifact["module"] as String
    val version = consoleLock["version"] as String
    val directory = gradle.gradleUserHomeDir.resolve("caches/modules-2/files-2.1/${consoleLock["group"]}/$module/$version")
    val jars = fileTree(directory).matching { include("**/$module-$version.jar") }.files
    check(jars.size == 1) { "Expected one locked console JAR in $directory; run .github/scripts/prepare-build.py" }
    artifact to jars.single()
}

val bundleRuntime by tasks.registering {
    dependsOn(packageMod, forgeBootstrapJar)
    inputs.files(forgeInstaller)
    inputs.file("distribution.json")
    inputs.file(rootProject.file("contracts/locks/forge-1.20.1.lock.json"))
    inputs.file(consoleLockFile)
    inputs.files(consoleJars.map { it.second })
    inputs.file(layout.buildDirectory.file("mods/meldrite.jar"))
    inputs.file(forgeBootstrapJar.flatMap { it.archiveFile })
    inputs.property("version", project.version.toString())
    outputs.dir(layout.buildDirectory.dir("executable-runtime"))
    outputs.file(layout.buildDirectory.file("distribution.json"))
    inputs.files(rustNativeLibraries.values)
    doLast {
        val output = layout.buildDirectory.dir("executable-runtime").get().asFile
        delete(output)
        output.mkdirs()
        rustNativeLibraries.forEach { (platform, source) ->
            if (source.isFile) {
                source.copyTo(output.resolve("META-INF/meldrite/native/$platform/${source.name}").apply { parentFile.mkdirs() }, overwrite = true)
            } else {
                logger.lifecycle("Rust native library not embedded for $platform: $source")
            }
        }
        val bundle = Properties()
        val installer = forgeInstaller.singleFile
        val installerLock = JsonSlurper().parse(rootProject.file("contracts/locks/forge-1.20.1.lock.json")) as Map<*, *>
        val installerHash = checksum(installer)
        check(installerHash == installerLock["sha256"] && installer.length() == (installerLock["size"] as Number).toLong()) {
            "Forge installer differs from the locked official artifact"
        }
        bundle.setProperty("artifactCount", (4 + consoleJars.size).toString())
        bundle.setProperty("0.path", "libraries/meldrite/$installerHash/${installer.name}")
        bundle.setProperty("0.sha256", installerHash)
        bundle.setProperty("0.size", installer.length().toString())
        bundle.setProperty("0.urlCount", "1")
        bundle.setProperty("0.url.0", installerLock["url"] as String)
        val mod = layout.buildDirectory.file("mods/meldrite.jar").get().asFile
        val modHash = checksum(mod)
        val modResource = "META-INF/meldrite/runtime/$modHash/meldrite.jar"
        mod.copyTo(output.resolve(modResource).apply { parentFile.mkdirs() })
        bundle.setProperty("1.path", "libraries/meldrite/$modHash/meldrite.jar")
        bundle.setProperty("1.sha256", modHash)
        bundle.setProperty("1.size", mod.length().toString())
        bundle.setProperty("1.resource", modResource)
        val runtimeMixin = installerLock["runtimeMixin"] as Map<*, *>
        for (field in listOf("path", "sha256", "size")) {
            bundle.setProperty("2.$field", runtimeMixin[field].toString())
        }
        bundle.setProperty("2.urlCount", "1")
        bundle.setProperty("2.url.0", runtimeMixin["url"] as String)
        bundle.setProperty("mixin", "2")
        bundle.setProperty("mixinReplaces", runtimeMixin["replaces"] as String)
        bundle.setProperty("2.launch", "true")
        bundle.setProperty("2.replaces", runtimeMixin["replaces"] as String)
        consoleJars.forEachIndexed { offset, (artifact, source) ->
            val index = offset + 3
            val sha256 = checksum(source)
            check(sha256 == artifact["sha256"]) { "Console dependency differs from its lock: $source" }
            val resource = "META-INF/meldrite/runtime/$sha256/${source.name}"
            source.copyTo(output.resolve(resource).apply { parentFile.mkdirs() })
            bundle.setProperty("$index.path", "libraries/meldrite/$sha256/${source.name}")
            bundle.setProperty("$index.sha256", sha256)
            bundle.setProperty("$index.size", source.length().toString())
            bundle.setProperty("$index.resource", resource)
            bundle.setProperty("$index.launch", "true")
            bundle.setProperty("$index.bootModule", "true")
            val module = artifact["module"] as String
            if (module in setOf("jline-reader", "jline-terminal")) {
                bundle.setProperty("$index.replaces", "libraries/org/jline/$module/3.12.1/$module-3.12.1.jar")
            }
        }
        val bootstrapIndex = 3 + consoleJars.size
        val bootstrapJar = forgeBootstrapJar.get().archiveFile.get().asFile
        val bootstrapHash = checksum(bootstrapJar)
        val bootstrapResource = "META-INF/meldrite/runtime/$bootstrapHash/${bootstrapJar.name}"
        bootstrapJar.copyTo(output.resolve(bootstrapResource).apply { parentFile.mkdirs() })
        bundle.setProperty("$bootstrapIndex.path", "libraries/meldrite/$bootstrapHash/${bootstrapJar.name}")
        bundle.setProperty("$bootstrapIndex.sha256", bootstrapHash)
        bundle.setProperty("$bootstrapIndex.size", bootstrapJar.length().toString())
        bundle.setProperty("$bootstrapIndex.resource", bootstrapResource)
        bundle.setProperty("bootstrap", bootstrapIndex.toString())
        val descriptor = (JsonSlurper().parse(file("distribution.json")) as Map<*, *>).entries
            .associate { it.key.toString() to it.value }.toMutableMap()
        for (key in listOf("target", "loader", "loaderVersion", "minecraftVersion", "profile", "javaFeature")) {
            bundle.setProperty(key, descriptor.getValue(key).toString())
        }
        bundle.setProperty("meldriteVersion", project.version.toString())
        bundle.setProperty("installer", "0")
        bundle.setProperty("mod", "1")
        bundle.writeMeldriteProperties(
            output.resolve("META-INF/meldrite/bundle.properties").apply { parentFile.mkdirs() },
            "Meldrite Forge executable distribution"
        )

        val runtime = Properties()
        val preparation = Properties()
        ZipFile(installer).use { archive ->
            // Retain Forge's diagnostic filters and file rotation while Meldrite owns terminal output.
            val loaderVersion = "${target.minecraftVersion}-${libs.versions.forge1201.get()}"
            val loader = checkNotNull(archive.getEntry("maven/net/minecraftforge/fmlloader/$loaderVersion/fmlloader-$loaderVersion.jar"))
            JarInputStream(archive.getInputStream(loader)).use { jar ->
                var entry = jar.nextJarEntry
                while (entry != null && entry.name != "log4j2.xml") entry = jar.nextJarEntry
                check(entry != null) { "Missing locked Forge logging configuration" }
                val factory = DocumentBuilderFactory.newInstance()
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
                val logging = factory.newDocumentBuilder().parse(jar)
                val terminals = logging.getElementsByTagName("TerminalConsole")
                check(terminals.length == 1) { "Expected one Forge terminal appender" }
                logging.renameNode(terminals.item(0), null, "Console")
                val layouts = logging.getElementsByTagName("PatternLayout")
                for (index in 0 until layouts.length) {
                    val layout = layouts.item(index) as org.w3c.dom.Element
                    while (layout.hasChildNodes()) layout.removeChild(layout.firstChild)
                    layout.setAttribute("pattern", "[%d{HH:mm:ss}] [%t/%level]: %minecraftFormatting{%msg{nolookup}}{strip}%n%xEx")
                }
                TransformerFactory.newInstance().newTransformer().transform(DOMSource(logging),
                    StreamResult(output.resolve("META-INF/meldrite/log4j2.xml")))
            }
            val libraries = linkedMapOf<String, Map<*, *>>()
            val profile = archive.getInputStream(archive.getEntry("install_profile.json")).use {
                JsonSlurper().parse(it)
            } as MutableMap<String, Any?>
            for (name in listOf("install_profile.json", "version.json")) {
                val document = if (name == "install_profile.json") profile else
                    archive.getInputStream(archive.getEntry(name)).use { JsonSlurper().parse(it) } as Map<*, *>
                (document["libraries"] as List<*>).forEach { entry ->
                    val artifact = (((entry as Map<*, *>)["downloads"] as Map<*, *>)["artifact"] as Map<*, *>)
                    libraries[artifact["path"] as String] = artifact
                }
            }
            val installation = installerLock["installation"] as Map<*, *>
            check(installation["contentHashFormat"] == "zip-entries-sha256-v1")
            val downloads = libraries.entries.map { (path, artifact) ->
                artifact.entries.associate { it.key.toString() to it.value } + ("path" to "libraries/$path")
            } + (installation["downloads"] as List<Map<String, Any?>>)
            preparation.setProperty("count", downloads.size.toString())
            downloads.forEachIndexed { index, artifact ->
                for (field in listOf("path", "sha1", "size", "url")) {
                    preparation.setProperty("$index.$field", artifact.getValue(field).toString())
                }
                val resource = "maven/" + (artifact["path"] as String).removePrefix("libraries/")
                if (archive.getEntry(resource) != null) preparation.setProperty("$index.resource", resource)
            }
            val generated = (installation["generatedArtifacts"] as List<Map<String, Any?>>)
                .associateBy { (it.getValue("path") as String).removePrefix("libraries/") }
            for ((path, artifact) in generated) libraries[path] = artifact + ("size" to -1)
            runtime.setProperty("count", libraries.size.toString())
            runtime.setProperty("contentHashFormat", installation["contentHashFormat"] as String)
            libraries.entries.forEachIndexed { index, entry ->
                runtime.setProperty("$index.path", "libraries/${entry.key}")
                runtime.setProperty("$index.sha1", entry.value["sha1"] as String)
                runtime.setProperty("$index.size", entry.value["size"].toString())
                generated[entry.key]?.let { artifact ->
                    for (field in listOf("contentSha256", "entries", "uncompressedSize")) {
                        runtime.setProperty("$index.$field", artifact.getValue(field).toString())
                    }
                }
            }
            val processors = (profile["processors"] as List<Map<String, Any?>>).map { it.toMutableMap() }
            check(processors.count { "DOWNLOAD_MOJMAPS" in (it["args"] as List<*>) } == 1)
            val preparedProcessors = processors.filter { "DOWNLOAD_MOJMAPS" !in (it["args"] as List<*>) }
            val extract = preparedProcessors.single { "EXTRACT_FILES" in (it["args"] as List<*>) }
            val forgePath = "{ROOT}/libraries/net/minecraftforge/forge/${target.minecraftVersion}-${libs.versions.forge1201.get()}"
            extract["args"] = listOf("--task", "EXTRACT_FILES", "--archive", "{INSTALLER}",
                "--from", "data/win_args.txt", "--to", "$forgePath/win_args.txt",
                "--from", "data/unix_args.txt", "--to", "$forgePath/unix_args.txt")
            val splitter = preparedProcessors.single {
                (it["jar"] as String).startsWith("net.minecraftforge:jarsplitter:") &&
                    "server" in (it["sides"] as List<*>)
            }
            check((splitter["outputs"] as Map<*, *>).keys == setOf("{MC_SLIM}", "{MC_EXTRA}"))
            // JVM compression differs. The fixed content hashes above verify every generated entry before publication.
            splitter.remove("outputs")
            profile["processors"] = preparedProcessors
            output.resolve("META-INF/meldrite/forge-install-profile.json").writeText(JsonOutput.toJson(profile))
            for (name in listOf("unix_args.txt", "win_args.txt")) {
                val bytes = archive.getInputStream(archive.getEntry("data/$name")).use { it.readBytes() }
                output.resolve("META-INF/meldrite/$name").writeBytes(bytes)
            }
        }
        runtime.writeMeldriteProperties(
            output.resolve("META-INF/meldrite/forge-runtime.properties"),
            "Official Forge downloads and fixed compression-independent generated JAR checksums"
        )
        preparation.writeMeldriteProperties(
            output.resolve("META-INF/meldrite/forge-install.properties"),
            "Official Forge and Mojang installation inputs"
        )
        descriptor["version"] = project.version.toString()
        descriptor["artifact"] = mapOf("path" to "mods/meldrite.jar", "sha256" to modHash, "size" to mod.length())
        descriptor["installer"] = installerLock
        layout.buildDirectory.file("distribution.json").get().asFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(descriptor)))
    }
}

val executableServerJar by tasks.registering(Jar::class) {
    group = "distribution"
    description = "Build the executable Forge server with the official installation and launch flow."
    dependsOn(bundleRuntime, tasks.named("classes"))
    from(sourceSets.main.get().output)
    from(project(":bootstrap-common").tasks.named<JavaCompile>("compileJava").flatMap { it.destinationDirectory }) {
        include("dev/meldrite/bootstrap/DependencyInstaller.class", "dev/meldrite/bootstrap/DependencyInstaller\$*.class",
            "dev/meldrite/bootstrap/LauncherConsole.class",
            "dev/meldrite/bootstrap/RuntimeAgent.class", "dev/meldrite/bootstrap/RuntimeAgent\$*.class",
            "dev/meldrite/bootstrap/NativeRuntimeOptions.class", "dev/meldrite/bootstrap/NativeRuntimeOptions\$*.class")
    }
    from(layout.buildDirectory.dir("executable-runtime"))
    destinationDirectory.set(layout.buildDirectory.dir("server"))
    archiveFileName.set("meldrite-${target.id}.jar")
    manifest.attributes["Main-Class"] = "dev.meldrite.distribution.mc1201.forge.ServerLauncher"
    manifest.attributes["Launcher-Agent-Class"] = "dev.meldrite.bootstrap.RuntimeAgent"
    val versionedJar = layout.buildDirectory.file("server/meldrite-${project.version}.jar")
    outputs.file(versionedJar)
    doLast { archiveFile.get().asFile.copyTo(versionedJar.get().asFile, overwrite = true) }
}

tasks.named("assemble") { dependsOn(executableServerJar) }
