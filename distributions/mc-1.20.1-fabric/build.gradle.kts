import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.security.MessageDigest
import java.util.Properties

plugins { id("meldrite.java") }

group = "dev.meldrite"
val target = checkNotNull(project.ownedMeldriteTarget)
val bootstrap = project(target.bootstrapProject)
evaluationDependsOn(bootstrap.path)
evaluationDependsOn(":bootstrap-common")
val distributionLibraries = bootstrap.tasks.named("distributionLibraries")
val distributionLibrariesFile = bootstrap.layout.buildDirectory.file("distribution/libraries.json")
val rustNativeLibraries = mapOf(
    "windows-x86_64" to rootProject.file("build/rust-map-colors/x86_64-pc-windows-msvc/meldrite_map_colors.dll"),
    "windows-aarch64" to rootProject.file("build/rust-map-colors/aarch64-pc-windows-msvc/meldrite_map_colors.dll"),
    "linux-x86_64" to rootProject.file("build/rust-map-colors/x86_64-unknown-linux-gnu/libmeldrite_map_colors.so"),
    "linux-aarch64" to rootProject.file("build/rust-map-colors/aarch64-unknown-linux-gnu/libmeldrite_map_colors.so"),
    "macos-x86_64" to rootProject.file("build/rust-map-colors/x86_64-apple-darwin/libmeldrite_map_colors.dylib"),
    "macos-aarch64" to rootProject.file("build/rust-map-colors/aarch64-apple-darwin/libmeldrite_map_colors.dylib")
)

dependencies {
    compileOnly(project(":bootstrap-common")) { isTransitive = false }
}

val gradleCache = gradle.gradleUserHomeDir.resolve("caches")
val productionMappings = gradleCache.resolve("modules-2/files-2.1/net.fabricmc/intermediary/1.20.1/20ba9399cb5a23aa06ea901eff0a84e648d866db/intermediary-1.20.1-v2.jar")
val sqliteJdbc = fileTree(gradleCache.resolve("modules-2/files-2.1/org.xerial/sqlite-jdbc/3.42.0.0"))
    .matching { include("**/sqlite-jdbc-3.42.0.0.jar") }
    .singleFile
val commonsLang = fileTree(gradleCache.resolve("modules-2/files-2.1/commons-lang/commons-lang/2.6-mohist"))
    .matching { include("**/commons-lang-2.6-mohist.jar") }
    .singleFile
val minecraftMetadata = gradleCache.resolve("fabric-loom/1.20.1/mojang_minecraft_info.json")

val packageMod by tasks.registering(Copy::class) {
    val remappedBootstrap = bootstrap.tasks.named("remapJar")
    dependsOn(remappedBootstrap)
    from(remappedBootstrap)
    into(layout.buildDirectory.dir("mods"))
    rename { "meldrite.jar" }
}

val distributionManifest by tasks.registering {
    dependsOn(packageMod, distributionLibraries)
    dependsOn("${target.adapterProject}:projectPaperApi")
    inputs.file(layout.buildDirectory.file("mods/meldrite.jar"))
    inputs.property("meldriteVersion", project.version.toString())
    inputs.file(rootProject.file("gradle/targets.json"))
    inputs.file(project(target.adapterProject).layout.buildDirectory.file("api/paper-api-1.20.1-meldrite.jar"))
    inputs.files(
        rootProject.file("contracts/profiles/paper-1.20.1/adventure-providers.json"),
        rootProject.file("contracts/profiles/paper-1.20.1/api-index.json"),
        rootProject.file("contracts/locks/paper-1.20.1.lock.json"),
        rootProject.file("contracts/profiles/paper-1.20.1/runtime-providers.json"),
        productionMappings,
        sqliteJdbc,
        commonsLang,
        minecraftMetadata,
        distributionLibrariesFile
    )
    outputs.file(layout.buildDirectory.file("distribution.json"))
    doLast {
        val artifact = layout.buildDirectory.file("mods/meldrite.jar").get().asFile
        check(artifact.isFile) { "Missing remapped bootstrap artifact: $artifact" }
        fun sha256(file: java.io.File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count > 0) digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
        }
        val libraries = JsonSlurper().parse(distributionLibrariesFile.get().asFile) as Map<*, *>
        fun libraryFiles(group: String): List<File> = (libraries[group] as List<*>).map { entry ->
            val library = entry as Map<*, *>
            val file = file(library["path"] as String)
            check(sha256(file) == library["sha256"]) { "Distribution dependency checksum mismatch: $file" }
            file
        }
        val modLibraries = libraryFiles("modLibraries")
        val loader = modLibraries
                .firstOrNull { it.name == "fabric-loader-0.19.5.jar" }
                ?: error("fabric-loader-0.19.5.jar was not resolved")
        val fabricApi = modLibraries
                .firstOrNull { it.name == "fabric-api-0.92.12+1.20.1.jar" }
                ?: error("fabric-api-0.92.12+1.20.1.jar was not resolved")
        val serverJar = gradleCache.resolve("fabric-loom/1.20.1/minecraft-server.jar")
        check(serverJar.isFile) { "Loom server jar is not available: $serverJar" }
        check(productionMappings.isFile) { "Intermediary mappings are not available: $productionMappings" }
        val root = rootProject.projectDir.toPath().toAbsolutePath().normalize()
        fun path(file: java.io.File): String = file.toPath().toAbsolutePath().normalize().toString()
        val commandNamed = listOf(
            "{root}/gradlew", "--no-daemon", "--offline", "-p", "{root}",
            "-Pmeldrite.serverDir={serverDir}", "-Pmeldrite.gameJavaHome={gameJavaHome}", "-Ptarget=${target.id}", "${target.bootstrapProject}:runServer",
            "--args=--nogui --port {port}")
        val commandIntermediary = listOf(
            "{java}", "-Xmx1G", "-XX:ActiveProcessorCount=4", "-Dfabric.gameJarPath={minecraftServerJar}", "-cp", "{runtimeClasspath}",
            "net.fabricmc.loader.impl.launch.server.FabricServerLauncher", "--nogui", "--port", "{port}")
        val providers = JsonSlurper().parse(rootProject.file("contracts/profiles/paper-1.20.1/adventure-providers.json")) as Map<*, *>
        val paperApiIndex = JsonSlurper().parse(rootProject.file("contracts/profiles/paper-1.20.1/api-index.json")) as Map<*, *>
        val paperLock = JsonSlurper().parse(rootProject.file("contracts/locks/paper-1.20.1.lock.json")) as Map<*, *>
        val paperRuntimeProviders = JsonSlurper().parse(rootProject.file("contracts/profiles/paper-1.20.1/runtime-providers.json")) as Map<*, *>
        val paperRuntimeArtifacts = (paperRuntimeProviders["artifacts"] as List<*>).map { it as Map<*, *> }
        val paperRoot = ((paperLock["roots"] as List<*>).single() as Map<*, *>)
        val paperApiFile = rootProject.file(paperRoot["cachePath"] as String)
        check(paperApiFile.isFile) { "Paper API contract artifact is not available: $paperApiFile" }
        val projectedPaperApi = project(target.adapterProject).layout.buildDirectory.file("api/paper-api-1.20.1-meldrite.jar").get().asFile
        check(projectedPaperApi.isFile) { "Projected Paper API artifact is not available: $projectedPaperApi" }
        val adventureArtifacts = (providers["artifacts"] as List<*>).map { it as Map<*, *> }
        check(adventureArtifacts.isNotEmpty()) { "Adventure runtime dependency contract is empty" }
        val paperApiArtifacts = (paperApiIndex["artifacts"] as List<*>).map { it as Map<*, *> }
                .filterNot {
                    val path = it["cachePath"] as String
                    path.contains("/org.ow2.asm/") || path.contains("/org.apache.logging.log4j/log4j-api/")
                            || path.contains("/org.slf4j/") || path.contains("/io.papermc.paper/paper-api/")
                }
        val adventureApi = adventureArtifacts.first { (it["coordinate"] as String).startsWith("net.kyori:adventure-api:") }
        val adventureApiFile = rootProject.file(adventureApi["cachePath"] as String)
        val launchLibraries = (listOf(loader, productionMappings, projectedPaperApi, sqliteJdbc, commonsLang)
                + paperApiArtifacts.map { rootProject.file(it["cachePath"] as String) }
                + adventureArtifacts.map { rootProject.file(it["cachePath"] as String) }
                + libraryFiles("launchLibraries")).distinct()
        val minecraftInfo = JsonSlurper().parse(minecraftMetadata) as Map<*, *>
        val minecraftDownloads = (minecraftInfo["downloads"] as Map<*, *>)["server"] as Map<*, *>
        val minecraftLibrarySources = (minecraftInfo["libraries"] as List<*>).mapNotNull { library ->
            val downloads = (library as Map<*, *>)["downloads"] as? Map<*, *> ?: return@mapNotNull null
            val download = downloads["artifact"] as? Map<*, *> ?: return@mapNotNull null
            (download["path"] as String).substringAfterLast('/') to (download["url"] as String)
        }.toMap()
        val lockedSources = (paperApiArtifacts + adventureArtifacts + paperRuntimeArtifacts).associate { entry ->
            val source = rootProject.file(entry["cachePath"] as String)
            val coordinate = (entry["coordinate"] as String).split(':')
            val version = (entry["resolvedVersion"] as? String) ?: coordinate[2]
            val url = (entry["sourceUrl"] as? String)
                    ?: "https://repo.maven.apache.org/maven2/${coordinate[0].replace('.', '/')}/${coordinate[1]}/$version/${source.name}"
            source.canonicalPath to url
        }
        fun centralSources(url: String): List<String> = listOf(url,
                url.replace("https://repo.maven.apache.org/maven2/", "https://repo1.maven.org/maven2/")).distinct()
        fun downloadSources(source: java.io.File): List<String> {
            // Generated projections and vendor-only artifacts remain in the small launcher.
            if (source.canonicalFile == projectedPaperApi.canonicalFile || source.canonicalFile == commonsLang.canonicalFile) return emptyList()
            lockedSources[source.canonicalPath]?.let { url ->
                if (url.startsWith("https://repo.maven.apache.org/maven2/")) return centralSources(url)
                if (url.startsWith("https://maven.fabricmc.net/")) return listOf(url)
                return emptyList()
            }
            minecraftLibrarySources[source.name]?.let { return listOf(it) }
            val parts = source.toPath().map { it.toString() }
            val cache = parts.indexOf("files-2.1")
            val localArtifacts = rootProject.file(".gradle/meldrite/artifacts").toPath().toAbsolutePath().normalize()
            val local = source.toPath().toAbsolutePath().normalize()
            val coordinates = if (cache >= 0 && parts.size > cache + 4) {
                parts.subList(cache + 1, cache + 4)
            } else {
                check(local.startsWith(localArtifacts)) { "No pinned download source for $source" }
                localArtifacts.relativize(local).map { it.toString() }.take(3)
            }
            check(coordinates.size == 3) { "Invalid dependency coordinates for $source" }
            val group = coordinates[0]
            val relative = "${group.replace('.', '/')}/${coordinates[1]}/${coordinates[2]}/${source.name}"
            return if (group == "net.fabricmc" || group.startsWith("net.fabricmc.")) {
                listOf("https://maven.fabricmc.net/$relative")
            } else centralSources("https://repo.maven.apache.org/maven2/$relative")
        }
        fun runtimeEntry(source: java.io.File): Map<String, Any> = mapOf("path" to path(source),
                "sha256" to sha256(source), "size" to source.length(), "urls" to downloadSources(source))
        val document = linkedMapOf(
            "schemaVersion" to 1,
            "id" to target.distributionId, "target" to target.id, "loader" to target.loader,
            "version" to project.version.toString(),
            "minecraftVersion" to target.minecraftVersion,
            "profile" to target.profile,
            "javaFeature" to target.javaFeature,
            "mappingNamespace" to "intermediary",
            "eulaPath" to "eula.txt",
            "artifact" to mapOf("path" to root.relativize(artifact.toPath()).toString().replace('\\', '/'), "sha256" to sha256(artifact)),
            "runtime" to mapOf(
                "fabricLoaderJar" to mapOf("path" to path(loader), "sha256" to sha256(loader)),
                "minecraftServerJar" to mapOf("path" to path(serverJar), "sha256" to sha256(serverJar),
                        "size" to serverJar.length(), "urls" to listOf(minecraftDownloads["url"] as String)),
                "classpath" to launchLibraries.map(::runtimeEntry),
                "adventureApi" to mapOf("path" to path(adventureApiFile), "sha256" to adventureApi["sha256"]),
                "modJars" to listOf(runtimeEntry(fabricApi))
            ),
            "toolchain" to mapOf(
                "loom" to "1.17.21", "loader" to "0.19.5", "fabricApi" to "0.92.12+1.20.1",
                "mappings" to "mojang-official-${target.minecraftVersion}"
            ),
            "apiProjection" to mapOf("sourcePath" to path(paperApiFile), "sourceSha256" to sha256(paperApiFile),
                    "projectedPath" to path(projectedPaperApi), "projectedSha256" to sha256(projectedPaperApi),
                    "transform" to "native-potion-effect-id-overflow-v1"),
            "launch" to mapOf("named" to commandNamed, "intermediary" to commandIntermediary)
        )
        layout.buildDirectory.file("distribution.json").get().asFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(document)) + "\n")
    }
}

val bundleRuntime by tasks.registering {
    dependsOn(distributionManifest)
    inputs.file(layout.buildDirectory.file("distribution.json"))
    outputs.dir(layout.buildDirectory.dir("executable-runtime"))
    inputs.files(rustNativeLibraries.values)
    doLast {
        val document = JsonSlurper().parse(layout.buildDirectory.file("distribution.json").get().asFile) as Map<*, *>
        val runtime = document["runtime"] as Map<*, *>
        val output = layout.buildDirectory.dir("executable-runtime").get().asFile
        output.deleteRecursively()
        output.mkdirs()
        rustNativeLibraries.forEach { (platform, source) ->
            if (source.isFile) {
                source.copyTo(output.resolve("META-INF/meldrite/native/$platform/${source.name}").apply { parentFile.mkdirs() }, overwrite = true)
            } else {
                logger.lifecycle("Rust native library not embedded for $platform: $source")
            }
        }
        val properties = Properties()
        val embedded = linkedMapOf<String, Int>()
        fun stage(entry: Map<*, *>): Int {
            val source = rootProject.file(entry["path"] as String)
            val expected = entry["sha256"] as String
            val digest = MessageDigest.getInstance("SHA-256")
            source.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (read > 0) digest.update(buffer, 0, read)
                }
            }
            val actual = digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(actual == expected) { "Distribution artifact checksum mismatch: $source" }
            val key = "$actual/${source.name}"
            return embedded.getOrPut(key) {
                val index = embedded.size
                val resource = "META-INF/meldrite/runtime/$key"
                val urls = (entry["urls"] as? List<*>)?.map { it as String }.orEmpty()
                if (urls.isEmpty()) {
                    source.copyTo(output.resolve(resource).apply { parentFile.mkdirs() }, overwrite = true)
                    properties.setProperty("$index.resource", resource)
                } else {
                    properties.setProperty("$index.urlCount", urls.size.toString())
                    urls.forEachIndexed { number, url -> properties.setProperty("$index.url.$number", url) }
                }
                properties.setProperty("$index.path", "libraries/meldrite/$key")
                properties.setProperty("$index.sha256", actual)
                properties.setProperty("$index.size", source.length().toString())
                index
            }
        }
        val classpath = (runtime["classpath"] as List<*>).map { stage(it as Map<*, *>) }.distinct()
        val minecraft = stage(runtime["minecraftServerJar"] as Map<*, *>)
        val mods = listOf(stage(document["artifact"] as Map<*, *>)) +
                (runtime["modJars"] as List<*>).map { stage(it as Map<*, *>) }
        properties.setProperty("artifactCount", embedded.size.toString())
        properties.setProperty("classpath", classpath.joinToString(","))
        properties.setProperty("minecraft", minecraft.toString())
        properties.setProperty("mods", mods.joinToString(","))
        for (key in listOf("target", "loader", "minecraftVersion", "profile")) {
            properties.setProperty(key, document[key] as String)
        }
        properties.setProperty("meldriteVersion", document["version"] as String)
        properties.setProperty("javaFeature", document["javaFeature"].toString())
        properties.setProperty("loaderVersion", (document["toolchain"] as Map<*, *>)["loader"] as String)
        val launch = (document["launch"] as Map<*, *>)["intermediary"] as List<*>
        properties.setProperty("mainClass", launch[launch.indexOf("{runtimeClasspath}") + 1] as String)
        properties.writeMeldriteProperties(
            output.resolve("META-INF/meldrite/bundle.properties"),
            "Portable Meldrite server distribution"
        )
    }
}

val executableServerJar by tasks.registering(Jar::class) {
    group = "distribution"
    description = "Build a self-contained server launched with java -jar."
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
    manifest.attributes["Main-Class"] = "dev.meldrite.distribution.mc1201.ServerLauncher"
    manifest.attributes["Launcher-Agent-Class"] = "dev.meldrite.distribution.mc1201.RuntimeClasspath"
    val versionedJar = layout.buildDirectory.file("server/meldrite-${project.version}.jar")
    outputs.file(versionedJar)
    doLast { archiveFile.get().asFile.copyTo(versionedJar.get().asFile, overwrite = true) }
}

tasks.named("assemble") { dependsOn(distributionManifest, executableServerJar) }
