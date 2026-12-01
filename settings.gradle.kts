import groovy.json.JsonSlurper

pluginManagement {
    val localRepositories = java.util.Properties()
    val localFile = file(".gradle/meldrite/local-repositories.properties")
    if (localFile.isFile) localFile.inputStream().use(localRepositories::load)
    repositories {
        maven("https://maven.fabricmc.net/")
        val localMirror = localRepositories.getProperty("pluginRepository")
        if (localMirror != null) maven(localMirror)
        gradlePluginPortal()
    }
    includeBuild("build-logic")
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://maven.fabricmc.net/")
        val localRepositories = java.util.Properties()
        val localFile = file(".gradle/meldrite/local-repositories.properties")
        if (localFile.isFile) localFile.inputStream().use(localRepositories::load)
        localRepositories.getProperty("centralRepository")?.let { maven(it) }
    }
}
rootProject.name = "Meldrite"
include(":foundation", ":bridge-spi", ":plugin-spi", ":testkit-runtime", ":testkit-contract")
project(":foundation").projectDir = file("modules/foundation")
project(":bridge-spi").projectDir = file("modules/bridge-spi")
project(":plugin-spi").projectDir = file("modules/plugin-spi")
project(":testkit-runtime").projectDir = file("testkit/runtime")
project(":testkit-contract").projectDir = file("build-tools/contracts")
include(":plugin-runtime")
project(":plugin-runtime").projectDir = file("modules/plugin-runtime")

include(":plugin-classloading")
project(":plugin-classloading").projectDir = file("modules/plugin-classloading")
include(":api-services", ":craft-common")
project(":api-services").projectDir = file("modules/api-services")
project(":craft-common").projectDir = file("modules/craft-common")

include(":registry")
project(":registry").projectDir = file("modules/registry")

include(":adventure")
project(":adventure").projectDir = file("modules/adventure")

include(":events")
project(":events").projectDir = file("modules/events")

include(":scheduler")
project(":scheduler").projectDir = file("modules/scheduler")

include(":commands")
project(":commands").projectDir = file("modules/commands")

include(":bootstrap-common", ":testkit-integration")
project(":bootstrap-common").projectDir = file("modules/bootstrap-common")
project(":testkit-integration").projectDir = file("testkit/integration")

include(":extension-api", ":remap-engine", ":compatibility-spi", ":compatibility-engine")
project(":extension-api").projectDir = file("modules/extension-api")
project(":remap-engine").projectDir = file("modules/remap-engine")
project(":compatibility-spi").projectDir = file("modules/compatibility-spi")
project(":compatibility-engine").projectDir = file("modules/compatibility-engine")

// The registry describes real targets only, not all possible MC/Loader combinations.
val targetRegistry = JsonSlurper().parse(file("gradle/targets.json")) as Map<*, *>
@Suppress("UNCHECKED_CAST")
val targets = targetRegistry["targets"] as Map<String, Map<String, Any>>
val defaultTarget = targetRegistry["defaultTarget"] as String
require(defaultTarget in targets) { "Unknown default target: $defaultTarget" }
val selectedTarget = providers.gradleProperty("target").getOrElse(defaultTarget)
require(!providers.gradleProperty("mc").isPresent) {
    "-Pmc no longer selects a build target; use -Ptarget=<minecraft>-<loader> (${targets.keys.joinToString()})"
}
require(selectedTarget in targets) { "Unsupported target: $selectedTarget (available: ${targets.keys.joinToString()})" }
val targetByProject = mutableMapOf<String, String>()
val adapters = mutableMapOf<String, String>()
val adapterMinecraft = mutableMapOf<String, String>()
for ((id, target) in targets) {
    val minecraft = target.getValue("minecraftVersion") as String
    val loader = target.getValue("loader") as String
    val profile = target.getValue("profile") as String
    require(minecraft.matches(Regex("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?")) && loader.matches(Regex("[a-z][a-z0-9]*"))
        && id == "$minecraft-$loader") { "Invalid target identity: $id" }
    require(profile.matches(Regex("[a-z][a-z0-9]*-[0-9.]+"))) { "Invalid API profile: $profile" }
    val versionDirectory = "versions/v${minecraft.replace('.', '_')}-$loader"
    require(target["versionDirectory"] == versionDirectory) { "Target $id must use $versionDirectory" }
    target["sharedNativeDirectory"]?.let { directory ->
        val expected = "versions/v${minecraft.replace('.', '_')}-common"
        require(directory == expected && file(expected).isDirectory) {
            "Shared native sources for $id must exist at $expected"
        }
    }
    val projects = mapOf(
        (target.getValue("bridgeProject") as String) to "$versionDirectory/bridge",
        (target.getValue("bootstrapProject") as String) to "$versionDirectory/bootstrap",
        (target.getValue("distributionProject") as String) to "distributions/mc-$id",
    )
    require(projects.size == 3) { "Target $id must have distinct bridge, bootstrap and distribution projects" }
    for ((path, directory) in projects) {
        require(path.endsWith("-$loader") && targetByProject.putIfAbsent(path, id) == null) {
            "Invalid or duplicate project $path for $id"
        }
        include(path)
        project(path).projectDir = file(directory)
    }
    val adapter = target.getValue("adapterProject") as String
    require(adapters.putIfAbsent(adapter, profile).let { it == null || it == profile }
        && adapterMinecraft.putIfAbsent(adapter, minecraft).let { it == null || it == minecraft }) {
        "Adapter $adapter is registered for conflicting profiles or Minecraft versions"
    }
}
require(adapters.values.toSet().size == adapters.size && adapters.keys.intersect(targetByProject.keys).isEmpty()) {
    "Each API profile must have one Loader-independent adapter project"
}
for ((path, profile) in adapters) {
    include(path)
    project(path).projectDir = file("adapters/$profile")
}
gradle.beforeProject {
    if (path == ":v1211-bootstrap-fabric") {
        repositories {
            exclusiveContent {
                forRepository {
                    maven("https://libraries.minecraft.net/")
                }
                filter {
                    includeVersion("org.lwjgl", "lwjgl-freetype", "3.3.3")
                }
            }
        }
    }
    if (this == rootProject) {
        extensions.extraProperties["meldrite.targets"] = targets
        extensions.extraProperties["meldrite.selected-target"] = selectedTarget
        extensions.extraProperties["meldrite.target-by-project"] = targetByProject
        extensions.extraProperties["meldrite.adapter-minecraft"] = adapterMinecraft
    }
}
