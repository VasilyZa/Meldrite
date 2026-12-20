import groovy.json.JsonSlurper
import groovy.json.JsonOutput
import java.security.MessageDigest
import java.util.HexFormat
import java.util.UUID
import javax.xml.parsers.DocumentBuilderFactory
plugins { id("meldrite.java") }
val fixtureTarget = project.meldriteTargets.getValue("1.20.1-fabric")
val fixtureManifest = rootProject.file("distributions/${fixtureTarget.distributionId}/build/distribution.json")
val nativeProbe = rootProject.file("${fixtureTarget.versionDirectory}/bootstrap/build/native-probes/intermediary.jar")
dependencies {
    implementation(project(":bootstrap-common"))
    implementation(project(":testkit-runtime"))
    testImplementation(project(":extension-api"))
    testImplementation(project(fixtureTarget.adapterProject))
}
val apiIndex = JsonSlurper().parse(rootProject.file("contracts/profiles/${fixtureTarget.profile}/api-index.json")) as Map<*, *>
val apiJars = (apiIndex["artifacts"] as List<*>).map { rootProject.file((it as Map<*, *>)["cachePath"] as String) }
tasks.test {
    check(project.selectedMeldriteTarget == fixtureTarget) { "The live integration suite requires -Ptarget=${fixtureTarget.id}" }
    javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(fixtureTarget.javaFeature)) })
    dependsOn("${fixtureTarget.distributionProject}:assemble")
    dependsOn("${fixtureTarget.bootstrapProject}:remapNativeProbeJar")
    dependsOn("bootstrapSTARTUPFixtureJar", "bootstrapPOSTWORLDFixtureJar", "protectionFixtureJar")
    inputs.file(nativeProbe)
        .withPropertyName("nativeProbeJar")
    inputs.file(fixtureManifest)
        .withPropertyName("nativeDistributionManifest")
    inputs.dir(layout.buildDirectory.dir("bootstrap-fixture")).withPropertyName("bootstrapFixtures")
    inputs.file(layout.buildDirectory.file("protection-fixture/protection.jar")).withPropertyName("protectionFixture")
    listOf("fabricModsDir", "meldrite.test.modsDir", "paperPluginsDir", "meldrite.test.pluginsDir").forEach { property ->
        providers.gradleProperty(property).orNull?.let { inputs.dir(it).withPropertyName(property) }
    }
    providers.gradleProperty("meldrite.pluginReplacements").orNull?.split(File.pathSeparator)?.forEach { replacement ->
        val separator = replacement.indexOf('=')
        if (separator > 0) inputs.file(replacement.substring(separator + 1)).withPropertyName("replacement." + replacement.substring(0, separator))
    }
    systemProperty("meldrite.root",rootProject.rootDir.absolutePath)
    systemProperty("meldrite.runtimeNamespace",providers.gradleProperty("runtimeNamespace").getOrElse("intermediary"))
    systemProperty("meldrite.bootstrapFixtures", layout.buildDirectory.dir("bootstrap-fixture").get().asFile.absolutePath)
    systemProperty("meldrite.protectionFixture", layout.buildDirectory.file("protection-fixture/protection.jar").get().asFile.absolutePath)
    systemProperty("meldrite.nativeProbeJar", nativeProbe.absolutePath)
    providers.gradleProperty("meldrite.eulaFile").orNull?.let { systemProperty("meldrite.eulaFile",it) }
    providers.gradleProperty("eulaFile").orNull?.let { systemProperty("meldrite.eulaFile",it) }
    providers.gradleProperty("java17Home").orNull?.let { systemProperty("meldrite.java17Home",it) }
    val serverJavaHome = providers.gradleProperty("meldrite.serverJavaHome")
        .orElse(providers.gradleProperty("java21Home"))
        .orElse(javaLauncher.map { it.metadata.installationPath.asFile.absolutePath })
    inputs.property("serverJavaHome", serverJavaHome)
    doFirst { systemProperty("meldrite.serverJavaHome", serverJavaHome.get()) }
    providers.gradleProperty("java11Home").orNull?.let { systemProperty("meldrite.java11Home",it) }
    providers.gradleProperty("java21Home").orNull?.let { systemProperty("meldrite.java21Home",it) }
    providers.gradleProperty("fabricModsDir").orNull?.let { systemProperty("meldrite.fabricModsDir", it) }
    providers.gradleProperty("meldrite.test.modsDir").orNull?.let { systemProperty("meldrite.test.modsDir", it) }
    providers.gradleProperty("fabricModExclude").orNull?.let { systemProperty("meldrite.fabricModExclude", it) }
    providers.gradleProperty("paperPluginsDir").orNull?.let { systemProperty("meldrite.paperPluginsDir", it) }
    providers.gradleProperty("meldrite.test.pluginsDir").orNull?.let { systemProperty("meldrite.test.pluginsDir", it) }
    providers.gradleProperty("paperPluginExclude").orNull?.let { systemProperty("meldrite.paperPluginExclude", it) }
    providers.gradleProperty("meldrite.serverJvmArgs").orNull?.let { systemProperty("meldrite.serverJvmArgs", it) }
    providers.gradleProperty("meldrite.pluginReplacements").orNull?.let { systemProperty("meldrite.pluginReplacements", it) }
}

val compileProtectionFixture = tasks.register<JavaCompile>("compileProtectionFixture") {
    dependsOn(rootProject.tasks.named("verifyContractArtifacts-${fixtureTarget.profile}"))
    source(rootProject.fileTree("testkit/fixtures/protection/src/main/java"))
    classpath = files(apiJars)
    destinationDirectory.set(layout.buildDirectory.dir("protection-fixture/classes"))
    options.release.set(17)
}

val protectionFixtureJar = tasks.register<Jar>("protectionFixtureJar") {
    dependsOn(compileProtectionFixture)
    from(compileProtectionFixture.flatMap { it.destinationDirectory })
    destinationDirectory.set(layout.buildDirectory.dir("protection-fixture"))
    archiveFileName.set("protection.jar")
    val descriptor = layout.buildDirectory.file("protection-fixture/plugin.yml")
    doFirst {
        descriptor.get().asFile.apply {
            parentFile.mkdirs()
            writeText("name: MeldriteProtection\nversion: '1.0.0'\nmain: fixture.protection.ProtectionPlugin\napi-version: '1.20'\n")
        }
    }
    from(descriptor) { rename { "plugin.yml" } }
}

val compileBootstrapFixture = tasks.register<JavaCompile>("compileBootstrapFixture") {
    dependsOn(rootProject.tasks.named("verifyContractArtifacts-${fixtureTarget.profile}"))
    source(rootProject.fileTree("testkit/fixtures/bootstrap/src/main/java"))
    classpath = files(apiJars)
    destinationDirectory.set(layout.buildDirectory.dir("bootstrap-fixture/classes"))
    options.release.set(17)
}
listOf("STARTUP", "POSTWORLD").forEach { phase ->
    tasks.register<Jar>("bootstrap${phase}FixtureJar") {
        dependsOn(compileBootstrapFixture)
        from(compileBootstrapFixture.flatMap { it.destinationDirectory })
        destinationDirectory.set(layout.buildDirectory.dir("bootstrap-fixture"))
        archiveFileName.set("$phase.jar")
        val descriptor = layout.buildDirectory.file("bootstrap-fixture/$phase/plugin.yml")
        doFirst {
            descriptor.get().asFile.apply { parentFile.mkdirs(); writeText("name: Bootstrap$phase\nversion: '1.0.0'\nmain: fixture.bootstrap.BootstrapPlugin\napi-version: '1.20'\nload: $phase\n") }
        }
        from(descriptor) { rename { "plugin.yml" } }
    }
}

// This source set consumes stopped Forge runs and has its own JUnit-only classpath.
val forgeEvidenceTarget = project.meldriteTargets.getValue("1.20.1-forge")
val forgeEvidenceSources = sourceSets.create("forgeProductionEvidence")
dependencies {
    add(forgeEvidenceSources.implementationConfigurationName, platform("org.junit:junit-bom:5.11.4"))
    add(forgeEvidenceSources.implementationConfigurationName, "org.junit.jupiter:junit-jupiter")
    add(forgeEvidenceSources.runtimeOnlyConfigurationName, "org.junit.platform:junit-platform-launcher:1.11.4")
}
val forgeEvidenceRun = providers.gradleProperty("meldrite.forgeProductionRun")
val forgeEvidenceVerifier = file("src/forgeProductionEvidence/python/verify_forge_production.py")
val forgeEvidenceClass = "dev.meldrite.integration.forge.ForgeProductionEvidenceTest"
val forgeEvidenceXml = rootProject.layout.projectDirectory.dir(
    "contracts/targets/${forgeEvidenceTarget.id}/evidence-reports/forge-production")
val forgeEvidenceOutput = layout.buildDirectory.dir("forge-production-evidence")
val forgeEvidenceReceipt = forgeEvidenceOutput.map { it.file("execution.json") }
val forgeEvidenceExecution = UUID.randomUUID().toString()
val prepareForgeProductionEvidence = tasks.register("prepareForgeProductionEvidence") {
    doLast {
        check(project.selectedMeldriteTarget == forgeEvidenceTarget) {
            "Forge production evidence requires -Ptarget=${forgeEvidenceTarget.id}"
        }
        val requestedProfile = providers.gradleProperty("profile").orNull
        check(requestedProfile == null || requestedProfile == forgeEvidenceTarget.profile) { "Wrong Forge API profile" }
        // Invalidate previous identities even when local test sources or runtime inputs are missing.
        delete(forgeEvidenceXml, forgeEvidenceOutput)
        check(forgeEvidenceVerifier.isFile && forgeEvidenceSources.allJava.files.any {
            it.name == "ForgeProductionEvidenceTest.java"
        }) { "Missing ignored Forge production evidence suite or verifier" }
        check(forgeEvidenceRun.isPresent && forgeEvidenceRun.get().isNotBlank()) {
            "Supply -Pmeldrite.forgeProductionRun=<frozen validation directory>"
        }
        check(rootProject.file(forgeEvidenceRun.get()).isDirectory) { "Missing Forge production run directory" }
        forgeEvidenceOutput.get().asFile.mkdirs()
    }
}
tasks.named(forgeEvidenceSources.compileJavaTaskName) { dependsOn(prepareForgeProductionEvidence) }
tasks.register<Test>("forgeProductionEvidenceTest") {
    group = "verification"
    description = "Check frozen Forge production assertions without starting a server."
    dependsOn(prepareForgeProductionEvidence, ":contractBehaviorFingerprint")
    testClassesDirs = forgeEvidenceSources.output.classesDirs
    classpath = forgeEvidenceSources.runtimeClasspath
    include("dev/meldrite/integration/forge/ForgeProductionEvidenceTest.class")
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(forgeEvidenceTarget.javaFeature))
    })
    maxParallelForks = 1
    outputs.upToDateWhen { false }
    outputs.cacheIf { false }
    reports.junitXml.outputLocation.set(forgeEvidenceXml)
    reports.html.outputLocation.set(forgeEvidenceOutput.map { it.dir("html") })
    binaryResultsDirectory.set(forgeEvidenceOutput.map { it.dir("binary") })
    val fingerprint = rootProject.layout.buildDirectory.file(
        "reports/meldrite/contractBehaviorFingerprint/${forgeEvidenceTarget.id}/process.log")
    inputs.file(fingerprint).withPropertyName("contractBehaviorFingerprint")
    inputs.file(forgeEvidenceVerifier).withPropertyName("forgeEvidenceVerifier")
    inputs.property("forgeProductionRun", forgeEvidenceRun.orElse(""))
    systemProperty("meldrite.root", rootProject.rootDir.absolutePath)
    systemProperty("meldrite.evidence.target", forgeEvidenceTarget.id)
    systemProperty("meldrite.evidence.python", providers.gradleProperty("meldrite.evidencePython").getOrElse("python3"))
    systemProperty("meldrite.evidence.verifier", forgeEvidenceVerifier.absolutePath)
    systemProperty("meldrite.evidence.receipt", forgeEvidenceReceipt.get().asFile.absolutePath)
    systemProperty("meldrite.evidence.execution", forgeEvidenceExecution)
    doFirst {
        systemProperty("meldrite.evidence.run", rootProject.file(forgeEvidenceRun.get()).absolutePath)
    }
    doLast {
        val receipt = JsonSlurper().parse(forgeEvidenceReceipt.get().asFile) as Map<*, *>
        check(receipt["status"] == "PASS" && receipt["target"] == forgeEvidenceTarget.id
            && receipt["executionId"] == forgeEvidenceExecution) { "Missing successful Forge evidence execution" }
        val report = forgeEvidenceXml.file("TEST-$forgeEvidenceClass.xml").asFile
        val parser = DocumentBuilderFactory.newInstance().apply {
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            setFeature("http://xml.org/sax/features/external-general-entities", false)
            setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        val suite = parser.newDocumentBuilder().parse(report).documentElement
        check(suite.getAttribute("tests") == "1" && suite.getAttribute("failures") == "0"
            && suite.getAttribute("errors") == "0" && suite.getAttribute("skipped") == "0") {
            "Forge evidence requires one executed, successful JUnit testcase"
        }
        val cases = suite.getElementsByTagName("testcase")
        check(cases.length == 1) { "Incomplete Forge JUnit report" }
        val case = cases.item(0) as org.w3c.dom.Element
        check(case.getAttribute("classname") == forgeEvidenceClass && case.getAttribute("name") == "frozenBusinessBatch()"
            && listOf("failure", "error", "skipped").all { case.getElementsByTagName(it).length == 0 }) {
            "Unexpected Forge JUnit testcase"
        }
        val workspaceSha256 = fingerprint.get().asFile.readText().trim()
        check(workspaceSha256.matches(Regex("[0-9a-f]{64}"))) { "Invalid contract behavior fingerprint" }
        val digest = MessageDigest.getInstance("SHA-256").digest(report.readBytes())
        report.resolveSibling(report.name + ".target.json").writeText(JsonOutput.toJson(mapOf(
            "schemaVersion" to 1, "target" to forgeEvidenceTarget.id,
            "minecraftVersion" to forgeEvidenceTarget.minecraftVersion, "loader" to forgeEvidenceTarget.loader,
            "profile" to forgeEvidenceTarget.profile, "testTask" to path,
            "testJavaFeature" to javaLauncher.get().metadata.languageVersion.asInt(),
            "workspaceSha256" to workspaceSha256, "reportSha256" to HexFormat.of().formatHex(digest),
            "productionEvidence" to receipt,
        )) + "\n")
    }
}
