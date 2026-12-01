import java.util.Properties
import java.io.ByteArrayOutputStream
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.attributes.Category
import org.gradle.api.attributes.LibraryElements
import org.gradle.api.attributes.Usage

plugins { base; `java-base` }
val contractAuditDependencies = configurations.dependencyScope("contractAuditDependencies")
val contractAuditClasspath = configurations.resolvable("contractAuditClasspath") {
    extendsFrom(contractAuditDependencies.get())
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
    }
}
dependencies { add(contractAuditDependencies.name, project(":testkit-contract")) }
val localRepositories = Properties()
val localRepositoryFile = file(".gradle/meldrite/local-repositories.properties")
if (localRepositoryFile.isFile) localRepositoryFile.inputStream().use(localRepositories::load)
@Suppress("UNCHECKED_CAST")
val targets = extensions.extraProperties["meldrite.targets"] as Map<String, Map<String, Any>>
val targetId = extensions.extraProperties["meldrite.selected-target"] as String
val target = targets.getValue(targetId)
val targetProfile = target.getValue("profile") as String
val requestedProfile = providers.gradleProperty("profile").orNull
val knownProfiles = targets.values.map { it.getValue("profile") as String }.toSet()
fun apiProfile(): String = (requestedProfile ?: targetProfile).also {
    require(it in knownProfiles) { "Unsupported profile: $it" }
}
fun checkTargetProfile() {
    require(requestedProfile == null || requestedProfile == targetProfile) {
        "Target $targetId requires profile $targetProfile (requested: $requestedProfile)"
    }
}
val distributionId = "mc-$targetId"
val liveSuiteProject = ":testkit-integration".takeIf { targetId == "1.20.1-fabric" }
fun projectPaths(spec: Map<String, Any>) =
    listOf("bridgeProject", "bootstrapProject", "distributionProject", "adapterProject").map { spec.getValue(it) as String }
val registeredProjectPaths = targets.values.flatMap(::projectPaths).toSet()
val selectedProjectPaths = projectPaths(target).toSet()
val targetProjects = subprojects.filter { it.path !in registeredProjectPaths || it.path in selectedProjectPaths }
val testProjects = targetProjects.filter { it.path != ":testkit-integration" || it.path == liveSuiteProject }
tasks.register("testTarget") {
    group = "verification"
    description = "Run the shared tests and the selected target's tests."
    checkTargetProfile()
    dependsOn(testProjects.map { "${it.path}:test" })
}
tasks.register("fixtureTestTarget") {
    group = "verification"
    description = "Run the shared and selected target fixture suites."
    checkTargetProfile()
    dependsOn(testProjects.map { "${it.path}:fixtureTest" })
}
// Explicit :test / :fixtureTest still work. Bare 'test' is Gradle's recursive task selector.
tasks.register("test") { group = "verification"; dependsOn("testTarget") }
tasks.register("fixtureTest") { group = "verification"; dependsOn("fixtureTestTarget") }
tasks.register("integrationTest") {
    group = "verification"
    description = "Run the 1.20.1-fabric live integration suite and shared fixtures."
    checkTargetProfile()
    require(liveSuiteProject != null) { "No live integration suite is registered for $targetId" }
    require(providers.gradleProperty("modset").getOrElse("fixture").isNotBlank()) { "modset must be non-empty" }
    require(providers.gradleProperty("scenario").getOrElse("all").isNotBlank()) { "scenario must be non-empty" }
    dependsOn("$liveSuiteProject:test")
}
tasks.register("forgeProductionEvidence") {
    group = "verification"
    description = "Verify a frozen 1.20.1-forge business run and issue its JUnit report identity."
    checkTargetProfile()
    require(targetId == "1.20.1-forge") { "Forge production evidence requires -Ptarget=1.20.1-forge" }
    dependsOn(":testkit-integration:forgeProductionEvidenceTest")
}
tasks.register<JavaExec>("verifyRelease") {
    group = "verification"
    description = "Verify the selected target's release policy and distribution manifest."
    checkTargetProfile()
    val requestedDistribution = providers.gradleProperty("distribution").orNull
    require(requestedDistribution == null || requestedDistribution == distributionId) {
        "Target $targetId requires distribution $distributionId (requested: $requestedDistribution)"
    }
    dependsOn(":testkit-contract:classes")
    mainClass.set("dev.meldrite.contract.ReleaseVerifier")
    args("verify", rootDir.absolutePath, "--target", targetId)
}
tasks.register<JavaExec>("lockTools") {
    group = "verification"
    dependsOn(":testkit-contract:classes")
    mainClass.set("dev.meldrite.contract.ArtifactLocker")
    doFirst {
        require(!gradle.startParameter.isOffline) { "Contract resolution is unavailable offline; run verifyContracts" }
        args("lock", "contracts/tools-input.json")
        localRepositories.getProperty("centralRepository")?.let { args("--central-repository", it) }
    }
}
tasks.register<JavaExec>("lockContracts") {
    group = "verification"
    dependsOn(":testkit-contract:classes", "lockTools")
    mainClass.set("dev.meldrite.contract.ArtifactLocker")
    doFirst {
        val profile = apiProfile()
        require(!gradle.startParameter.isOffline) { "Contract resolution is unavailable offline; run verifyContracts" }
        args("lock", if (profile == "paper-1.20.1") "contracts/lock-input.json" else "contracts/lock-input-$profile.json")
        localRepositories.getProperty("centralRepository")?.let { args("--central-repository", it) }
    }
}
tasks.register<JavaExec>("verifyContracts") {
    group = "verification"
    checkTargetProfile()
    dependsOn(targetProjects.map { "${it.path}:classes" })
    mainClass.set("dev.meldrite.contract.ContractAudit")
    args("verify", rootDir.absolutePath, "--target", targetId)
    jvmArgs("-Xmx2g")
}
fun JavaExec.verifyApiArtifacts(profile: String) {
    group = "verification"
    dependsOn(":testkit-contract:classes")
    mainClass.set("dev.meldrite.contract.LockVerifier")
    args("verify", "contracts/locks/$profile.lock.json", "contracts/locks/tools.lock.json", "--cache", rootDir.absolutePath)
}
tasks.register<JavaExec>("verifyContractArtifacts") { verifyApiArtifacts(apiProfile()) }
for (profile in knownProfiles) {
    tasks.register<JavaExec>("verifyContractArtifacts-$profile") { verifyApiArtifacts(profile) }
}
tasks.register<JavaExec>("generateContracts") {
    group = "verification"
    description = "Explicitly regenerate the locked inventory and initial unsupported bindings for the selected target."
    checkTargetProfile()
    dependsOn(":testkit-contract:classes")
    mainClass.set("dev.meldrite.contract.ContractAudit")
    args("generate", rootDir.absolutePath, "--target", targetId)
    jvmArgs("-Xmx2g")
}
tasks.register<JavaExec>("contractBehaviorFingerprint") {
    group = "verification"
    description = "Print the current evidence fingerprint for the selected target; does not issue evidence."
    checkTargetProfile()
    dependsOn(":testkit-contract:classes")
    mainClass.set("dev.meldrite.contract.ContractAudit")
    args("fingerprint", rootDir.absolutePath, "--target", targetId)
}
val architectureProjectGraphs = subprojects.map { candidate ->
    candidate.tasks.register("architectureProjectGraph") {
        group = "verification"
        dependsOn("${candidate.path}:classes")
        val output = candidate.layout.buildDirectory.file("reports/meldrite/architecture-graph.json")
        outputs.file(output)
        outputs.upToDateWhen { false }
        doLast {
            @Suppress("UNCHECKED_CAST")
            val targetByProject = rootProject.extensions.extraProperties["meldrite.target-by-project"] as Map<String, String>
            // Loom's nested JAR configuration is separate from the compile/runtime graphs below.
            candidate.configurations.findByName("include")?.allDependencies
                ?.withType(org.gradle.api.artifacts.ProjectDependency::class.java)?.forEach { dependency ->
                    val owner = targetByProject[dependency.path]
                    require(owner == null || owner == targetByProject[candidate.path]) {
                        "CROSS_TARGET_PACKAGING: ${candidate.path} must not embed ${dependency.path} ($owner)"
                    }
                }
            val compile = candidate.configurations.getByName("compileClasspath")
            val projectEdges = compile.allDependencies.withType(org.gradle.api.artifacts.ProjectDependency::class.java)
                .map { it.path }.sorted()
            val directExternal = compile.allDependencies.withType(org.gradle.api.artifacts.ExternalModuleDependency::class.java)
                .map { "${it.group}:${it.name}" }.sorted()
            val resolvedExternal = compile.incoming.resolutionResult.allComponents.mapNotNull { component ->
                val id = component.id
                if (id is org.gradle.api.artifacts.component.ModuleComponentIdentifier) "${id.group}:${id.module}:${id.version}" else null
            }.distinct().sorted()
            val runtime = candidate.configurations.getByName("runtimeClasspath")
            val runtimeEdges = runtime.allDependencies.withType(org.gradle.api.artifacts.ProjectDependency::class.java)
                .map { it.path }.sorted()
            val runtimeDirect = runtime.allDependencies.withType(org.gradle.api.artifacts.ExternalModuleDependency::class.java)
                .map { "${it.group}:${it.name}" }.sorted()
            val runtimeResolved = runtime.incoming.resolutionResult.allComponents.mapNotNull { component ->
                val id = component.id
                if (id is org.gradle.api.artifacts.component.ModuleComponentIdentifier) "${id.group}:${id.module}:${id.version}" else null
            }.distinct().sorted()
            fun fileArtifacts(configuration: org.gradle.api.artifacts.Configuration): List<String> = configuration.incoming.artifacts.artifacts
                .filter { artifact ->
                    val id = artifact.id.componentIdentifier
                    id !is org.gradle.api.artifacts.component.ModuleComponentIdentifier && id !is org.gradle.api.artifacts.component.ProjectComponentIdentifier
                }.map { it.file.absolutePath }.distinct().sorted()
            val document = mapOf(
                "project" to candidate.path,
                "projectEdges" to projectEdges,
                "directExternalCompileDependencies" to directExternal,
                "resolvedExternalCompileDependencies" to resolvedExternal,
                "runtimeProjectEdges" to runtimeEdges,
                "directExternalRuntimeDependencies" to runtimeDirect,
                "resolvedExternalRuntimeDependencies" to runtimeResolved,
                "resolvedFileCompileDependencies" to fileArtifacts(compile),
                "resolvedFileRuntimeDependencies" to fileArtifacts(runtime)
            )
            output.get().asFile.apply {
                parentFile.mkdirs()
                writeText(JsonOutput.prettyPrint(JsonOutput.toJson(document)) + "\n")
            }
        }
    }
}
tasks.register<JavaExec>("verifyArchitecture") {
    group = "verification"
    // Task paths configure each owner before its graph resolves the Java lifecycle tasks.
    dependsOn(subprojects.map { "${it.path}:architectureProjectGraph" })
    mainClass.set("dev.meldrite.contract.ArchitectureVerifier")
    doFirst {
        val projectGraphs = architectureProjectGraphs.map { task ->
            JsonSlurper().parse(task.get().outputs.files.singleFile) as Map<*, *>
        }
        val graph = linkedMapOf<String, Any>("schemaVersion" to 2)
        for (key in listOf("projectEdges", "directExternalCompileDependencies", "resolvedExternalCompileDependencies",
                "runtimeProjectEdges", "directExternalRuntimeDependencies", "resolvedExternalRuntimeDependencies",
                "resolvedFileCompileDependencies", "resolvedFileRuntimeDependencies")) {
            graph[key] = projectGraphs.associate { (it["project"] as String) to checkNotNull(it[key]) }
        }
        val graphFile = rootProject.layout.buildDirectory.file("reports/meldrite/verifyArchitecture/gradle-graph.json").get().asFile
        graphFile.parentFile.mkdirs()
        graphFile.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(graph)))
        args(rootDir.absolutePath, graphFile.absolutePath)
    }
}
tasks.withType<JavaExec>().configureEach {
        val output = ByteArrayOutputStream()
        standardOutput = output
        errorOutput = output
        isIgnoreExitValue = true
        val reportKey = when (name) {
            "verifyContracts", "generateContracts", "verifyRelease", "contractBehaviorFingerprint" -> "$name/$targetId"
            "verifyContractArtifacts", "lockContracts" -> "$name/${apiProfile()}"
            else -> name
        }
        val reportDirectory = rootProject.layout.buildDirectory.dir("reports/meldrite/$reportKey")
        doLast {
            val report = reportDirectory.get().asFile
            report.mkdirs()
            val processOutput = output.toString("UTF-8")
            report.resolve("process.log").writeText(processOutput)
            val exitCode = executionResult.get().exitValue
            val javaFeature = javaLauncher.get().metadata.languageVersion.asInt()
            report.resolve("execution.json").writeText("""{"exitCode":$exitCode,"java":$javaFeature,"processLog":"process.log"}""")
            logger.lifecycle(processOutput.trimEnd())
            if (exitCode != 0) throw GradleException("$name failed with exit code $exitCode; see ${report.resolve("process.log")}")
        }
        classpath = files(contractAuditClasspath)
        javaLauncher.convention(project.extensions.getByType<JavaToolchainService>().launcherFor {
            // The locked API inventory includes inherited JDK symbols. Generate and verify it
            // on the same Java 17 baseline, independent of the game's runtime Java version.
            languageVersion.set(JavaLanguageVersion.of(17))
        })
}
