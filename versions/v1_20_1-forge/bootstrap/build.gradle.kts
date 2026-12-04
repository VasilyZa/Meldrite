import groovy.json.JsonSlurper
import groovy.json.JsonOutput
import java.security.MessageDigest

plugins {
    alias(libs.plugins.forgegradle)
    alias(libs.plugins.forge.renamer)
    id("meldrite.java")
}

val target = checkNotNull(project.ownedMeldriteTarget)
useMeldriteNativeSources()
useMeldriteNativeVectorSources()
val accessTransformer = meldriteForgeAccessTransformer()
configureMeldriteForgeMavenizer(target, accessTransformer)

val embeddedModules = listOf(
    ":foundation", ":bridge-spi", ":plugin-spi", ":plugin-runtime", ":plugin-classloading",
    ":bootstrap-common", ":api-services", ":registry", ":craft-common", ":events", ":scheduler",
    ":commands", ":extension-api", target.adapterProject, ":adventure", target.bridgeProject
)
embeddedModules.forEach { evaluationDependsOn(it) }

fun cachedJar(coordinate: String): File {
    val (group, module, version) = coordinate.split(':')
    val directory = gradle.gradleUserHomeDir.resolve("caches/modules-2/files-2.1/$group/$module/$version")
    val jars = fileTree(directory).matching { include("**/$module-$version.jar") }.files
    check(jars.size == 1) { "Expected one cached $coordinate JAR in $directory; run .github/scripts/prepare-build.py" }
    return jars.single()
}

fun verifiedJar(jar: File, expectedSha256: String): File {
    check(jar.isFile) { "Missing locked runtime dependency $jar; run .github/scripts/prepare-build.py" }
    val actual = MessageDigest.getInstance("SHA-256").digest(jar.readBytes())
        .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    check(actual == expectedSha256) { "Locked dependency checksum mismatch: $jar" }
    return jar
}

val buildDependencyLock = JsonSlurper().parse(rootProject.file(".github/build-dependencies.lock.json")) as Map<*, *>
val buildArtifacts = (buildDependencyLock["artifacts"] as List<*>).map { it as Map<*, *> }
    .associateBy { it["coordinate"] as String }

fun buildRuntimeJar(coordinate: String): File {
    val artifact = checkNotNull(buildArtifacts[coordinate]) { "Missing build dependency lock for $coordinate" }
    val (group, module, version) = coordinate.split(':')
    val jar = if (artifact["cache"] == "project") {
        rootProject.file(".gradle/meldrite/artifacts/$group/$module/$version/$module-$version.jar")
    } else {
        cachedJar(coordinate)
    }
    return verifiedJar(jar, artifact["sha256"] as String)
}

val sqliteJar = buildRuntimeJar("org.xerial:sqlite-jdbc:3.42.0.0")
val commonsLangJar = buildRuntimeJar("commons-lang:commons-lang:2.6-mohist")
val resolverRuntimeJars = listOf(
    "org.apache.maven.resolver:maven-resolver-connector-basic:1.6.3",
    "org.apache.maven.resolver:maven-resolver-transport-http:1.6.3",
    "org.apache.httpcomponents:httpclient:4.5.13",
    "org.apache.httpcomponents:httpcore:4.4.15",
    "commons-logging:commons-logging:1.2",
    "javax.inject:javax.inject:1"
).map { buildRuntimeJar(it) }

val paperRuntimeLibraries by configurations.creating
val paperRuntimeContract = JsonSlurper().parse(rootProject.file("contracts/profiles/${target.profile}/runtime-providers.json")) as Map<*, *>
val paperRuntimeJars = (paperRuntimeContract["artifacts"] as List<*>).map { entry ->
    val artifact = entry as Map<*, *>
    verifiedJar(rootProject.file(artifact["cachePath"] as String), artifact["sha256"] as String)
}
val consoleRuntime by configurations.creating
val consoleLock = JsonSlurper().parse(rootProject.file("contracts/locks/console-3.25.1.lock.json")) as Map<*, *>
val consoleJars = (consoleLock["artifacts"] as List<*>).map { entry ->
    val artifact = entry as Map<*, *>
    val coordinate = "${consoleLock["group"]}:${artifact["module"]}:${consoleLock["version"]}"
    verifiedJar(cachedJar(coordinate), artifact["sha256"] as String)
}
val resolverRuntime by configurations.creating

minecraft {
    mappings("official", target.minecraftVersion)
    runs {
        register("server") {
            workingDir = rootProject.layout.projectDirectory.dir(
                providers.gradleProperty("meldrite.serverDir").getOrElse("run/${target.id}")
            )
            args("--nogui")
        }
    }
}
repositories {
    minecraft.mavenizer(this).metadataSources {
        gradleMetadata()
        mavenPom()
    }
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
}
val forgeDependency = minecraft.dependency("net.minecraftforge:forge:${target.minecraftVersion}-${libs.versions.forge1201.get()}")
configureMeldriteForgeDependency(target, forgeDependency)

val forgeRuntimeIntermediary by configurations.creating { isTransitive = false }
val forgeRuntimeToObf by configurations.creating { isTransitive = false }
val forgeRuntimeToSrg by configurations.creating { isTransitive = false }
val mixinExtrasRuntime by configurations.creating { isTransitive = false }
dependencies {
    add(forgeRuntimeIntermediary.name, "net.fabricmc:intermediary:1.20.1:v2")
    addProvider(forgeRuntimeToObf.name, minecraft.dependency.toObf)
    addProvider(forgeRuntimeToSrg.name, minecraft.dependency.toSrg)
    implementation(forgeDependency)
    embeddedModules.forEach { implementation(project(it)) }
    compileOnly(files(rootProject.file(".gradle/meldrite/artifacts/io.papermc.paper/paper-api/1.20.1-R0.1-SNAPSHOT/paper-api-1.20.1-R0.1-20230921.165944-178.jar")))
    compileOnly(files(rootProject.file(".gradle/meldrite/artifacts/net.md-5/bungeecord-chat/1.20-R0.1-deprecated+build.14/bungeecord-chat-1.20-R0.1-deprecated+build.14.jar")))
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.5") { isTransitive = false }
    annotationProcessor("io.github.llamalad7:mixinextras-common:0.5.5") { isTransitive = false }
    runtimeOnly("io.github.llamalad7:mixinextras-forge:0.5.5") { isTransitive = false }
    add(mixinExtrasRuntime.name, "io.github.llamalad7:mixinextras-forge:0.5.5")
    implementation(files(sqliteJar, commonsLangJar))
    implementation(files(consoleJars))
    runtimeOnly(files(paperRuntimeJars, resolverRuntimeJars))
    add(paperRuntimeLibraries.name, files(paperRuntimeJars))
    add(consoleRuntime.name, files(consoleJars))
    add(resolverRuntime.name, files(resolverRuntimeJars))
    annotationProcessor("org.spongepowered:mixin:0.8.7:processor")
}

val forgeRuntimeReflection = rootProject.layout.projectDirectory.file(
    "versions/v1_20_1-common/mappings/resources/meldrite/mappings/1.20.1/reflection-names.tiny.gz"
)
val forgeMappingResources = layout.buildDirectory.dir("generated/forgeRuntimeMappings")
val generateForgeRuntimeMappings by tasks.registering(JavaExec::class) {
    dependsOn(tasks.named("compileJava"))
    mainClass.set("dev.meldrite.v1201.forge.bootstrap.ForgeRuntimeMappings")
    classpath = files(tasks.named<JavaCompile>("compileJava").flatMap { it.destinationDirectory }) + configurations.compileClasspath.get()
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(17)) })
    inputs.files(forgeRuntimeIntermediary, forgeRuntimeToObf, forgeRuntimeToSrg)
    inputs.file(forgeRuntimeReflection)
    outputs.dir(forgeMappingResources)
    doFirst {
        setArgs(listOf(forgeRuntimeIntermediary.singleFile.absolutePath,
            forgeRuntimeToObf.singleFile.absolutePath, forgeRuntimeToSrg.singleFile.absolutePath,
            forgeRuntimeReflection.asFile.absolutePath, forgeMappingResources.get().asFile.absolutePath))
    }
}

// Minecraft and Forge already supply these providers. Their modules retain class identity.
val nativeProviderModules = setOf(
    "com.google.guava:guava", "com.google.guava:failureaccess", "com.google.code.gson:gson",
    "org.joml:joml", "it.unimi.dsi:fastutil", "org.slf4j:slf4j-api",
    "org.apache.logging.log4j:log4j-api", "org.apache.commons:commons-lang3", "org.apache.maven:maven-artifact",
    "org.ow2.asm:asm", "org.ow2.asm:asm-commons", "org.ow2.asm:asm-tree"
)
val apiContract = JsonSlurper().parse(rootProject.file("contracts/profiles/${target.profile}/api-index.json")) as Map<*, *>
val apiArtifacts = (apiContract["artifacts"] as List<*>).map { it as Map<*, *> }
val nestedLibraries = linkedMapOf<String, File>()
nestedLibraries["io.github.llamalad7:mixinextras-forge:0.5.5"] = mixinExtrasRuntime.singleFile
apiArtifacts.filter { artifact ->
    val coordinate = artifact["coordinate"] as String
    coordinate.substringBeforeLast(':') !in nativeProviderModules && !coordinate.startsWith("io.papermc.paper:paper-api:")
}.forEach { artifact ->
    nestedLibraries[artifact["coordinate"] as String] = verifiedJar(
        rootProject.file(artifact["cachePath"] as String), artifact["sha256"] as String)
}
(paperRuntimeContract["artifacts"] as List<*>).map { it as Map<*, *> }.forEach { artifact ->
    nestedLibraries[artifact["coordinate"] as String] = verifiedJar(
        rootProject.file(artifact["cachePath"] as String), artifact["sha256"] as String)
}
(listOf("org.xerial:sqlite-jdbc:3.42.0.0", "commons-lang:commons-lang:2.6-mohist") + listOf(
    "org.apache.maven.resolver:maven-resolver-connector-basic:1.6.3",
    "org.apache.maven.resolver:maven-resolver-transport-http:1.6.3",
    "org.apache.httpcomponents:httpclient:4.5.13", "org.apache.httpcomponents:httpcore:4.4.15",
    "commons-logging:commons-logging:1.2", "javax.inject:javax.inject:1"
)).forEach { nestedLibraries[it] = buildRuntimeJar(it) }

val nestedResources = layout.buildDirectory.dir("generated/forgeLibraries")
// Maven's model artifacts overlap each other and Forge's maven-artifact module.
// Keep their original JARs and service descriptors together in the host's prepared library realm.
val resolverLibraries = nestedLibraries.filterKeys {
    it.startsWith("org.apache.maven:") || it.startsWith("org.apache.maven.resolver:")
}
val packageForgeLibraries by tasks.registering {
    inputs.files(nestedLibraries.values)
    inputs.property("coordinates", nestedLibraries.keys.toList())
    outputs.dir(nestedResources)
    doLast {
        val output = nestedResources.get().asFile
        delete(output)
        val entries = nestedLibraries.filterKeys { it !in resolverLibraries }.map { (coordinate, source) ->
            val (group, module, version) = coordinate.split(':')
            val path = "META-INF/jarjar/${source.name}"
            source.copyTo(output.resolve(path).apply { parentFile.mkdirs() })
            mapOf("identifier" to mapOf("group" to group, "artifact" to module),
                "version" to mapOf("range" to "[$version]", "artifactVersion" to version),
                "path" to path, "isObfuscated" to false)
        }
        output.resolve("META-INF/jarjar/metadata.json").writeText(
            JsonOutput.prettyPrint(JsonOutput.toJson(mapOf("jars" to entries))) + "\n")
        val resolverManifest = mutableListOf("artifactCount=${resolverLibraries.size}")
        resolverLibraries.values.forEachIndexed { index, source ->
            val sha256 = MessageDigest.getInstance("SHA-256").digest(source.readBytes())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            val resource = "meldrite/forge/runtime-libraries/${source.name}"
            source.copyTo(output.resolve(resource).apply { parentFile.mkdirs() })
            resolverManifest += listOf("$index.path=libraries/meldrite/forge/$sha256.jar",
                "$index.sha256=$sha256", "$index.size=${source.length()}", "$index.resource=$resource")
        }
        output.resolve("meldrite/forge/runtime-libraries.properties").writeText(
            resolverManifest.joinToString("\n", postfix = "\n"))
    }
}

// Craft and Paper share a few packages. Keep the projected API in the same module as its implementations.
val projectedPaperApi = project(target.adapterProject).layout.buildDirectory.file("api/paper-api-1.20.1-meldrite.jar")
renamer.enableMixinRefmaps {
    config("meldrite-forge.mixins.json")
    config("meldrite-forge-lifecycle.mixins.json")
    refMap = "meldrite-forge.refmap.json"
}
tasks.named<JavaCompile>("compileJava") {
    doLast {
        // Renamer packages the annotation processor's refmap directly. Canonicalize its object keys.
        val refmap = (extensions.extraProperties.get("refMapFile") as Provider<*>).get() as File
        fun sortedJson(value: Any?): Any? = when (value) {
            is Map<*, *> -> value.entries.associate { (key, entry) -> key as String to sortedJson(entry) }.toSortedMap()
            is List<*> -> value.map { sortedJson(it) }
            else -> value
        }
        refmap.writeText(JsonOutput.toJson(sortedJson(JsonSlurper().parse(refmap))) + "\n")
    }
}
renamer.classes(tasks.named<Jar>("jar")) {
    archiveClassifier = "srg"
    // Remap bundled Mojmap AT members with the same toSrg mappings as the classes.
    accessTransformers.set(true)
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(target.javaFeature))
    })
    mappings(renamer.mixin.generatedMappings)
}
// Forge narrows ejectItems' source parameter and retains its Mojmap name in the production JAR.
// Merge the real patched signature into both the Mixin AP input and the production remapper.
val forgePatchedMappings = renamer.merge("mergeForgePatchedMappings") {
    map(minecraft.dependency.toSrg)
    map(files("mappings/forge-patches.tsrg"))
}
renamer.mappings(forgePatchedMappings)

tasks.named<ProcessResources>("processResources") {
    dependsOn(generateForgeRuntimeMappings, packageForgeLibraries)
    from(forgeMappingResources)
    from(nestedResources)
    from(accessTransformer) { into("META-INF") }
    inputs.property("version", project.version.toString())
    filesMatching("META-INF/mods.toml") { expand("version" to project.version.toString()) }
}
tasks.named<Jar>("jar") {
    // The launcher helper belongs to its own parent module, outside the transformed game layer.
    exclude("dev/meldrite/v1201/forge/launch/**")
    dependsOn(project(target.adapterProject).tasks.named("projectPaperApi"))
    from(projectedPaperApi.map { zipTree(it) }) {
        exclude("META-INF/MANIFEST.MF", "module-info.class", "META-INF/versions/**/module-info.class")
    }
    archiveBaseName.set("meldrite-${target.id}-mod")
    manifest.attributes["MixinConfigs"] = "meldrite-forge.mixins.json,meldrite-forge-lifecycle.mixins.json"
    // All Meldrite classes share the mod's transformed module. Minecraft and Forge stay in their own modules.
    embeddedModules.forEach { path ->
        from(project(path).extensions.getByType<SourceSetContainer>().named("main").map { it.output })
    }
    from(project(target.adapterProject).extensions.getByType<SourceSetContainer>().named("vector").map { it.output })
}
tasks.named("assemble") { dependsOn("renameJar") }
