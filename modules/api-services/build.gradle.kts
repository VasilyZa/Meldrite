import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.File
import java.security.MessageDigest
import java.util.HexFormat
plugins { id("meldrite.java") }
dependencies { api(project(":bridge-spi")); api(project(":registry")); api(project(":plugin-spi")); testImplementation(project(":testkit-runtime")) }

val fixtureTarget = project.meldriteTargets.getValue("1.20.1-fabric")
val profileIndex = JsonSlurper().parse(rootProject.file("contracts/profiles/${fixtureTarget.profile}/api-index.json")) as Map<*, *>
val profileJars = (profileIndex["artifacts"] as List<*>).map { rootProject.file((it as Map<*, *>)["cachePath"] as String) }
dependencies {
    testImplementation(project(fixtureTarget.adapterProject))
    testImplementation(project(":craft-common"))
    testImplementation(project(":plugin-runtime"))
    testImplementation(project(":plugin-classloading"))
    testImplementation(project(":scheduler"))
    testImplementation(project(":events"))
    testImplementation(files(profileJars))
    // These plugin fixtures use shared 1.20.1 legacy mappings with a Fabric target identity.
    testRuntimeOnly(files(rootProject.file("versions/v1_20_1-common/mappings/resources")))
}
tasks.test {
    systemProperty("meldrite.apiJars", profileJars.joinToString(File.pathSeparator))
    // These mapping fixtures execute with a Fabric target identity.
    // Only issue report identities for the target this suite actually exercises.
    if (project.selectedMeldriteTarget == fixtureTarget) {
        javaLauncher.set(javaToolchains.launcherFor { languageVersion.set(JavaLanguageVersion.of(fixtureTarget.javaFeature)) })
        dependsOn(":contractBehaviorFingerprint")
        val fingerprint = rootProject.layout.buildDirectory.file(
            "reports/meldrite/contractBehaviorFingerprint/${fixtureTarget.id}/process.log")
        inputs.file(fingerprint).withPropertyName("contractBehaviorFingerprint")
        doLast {
            val workspaceSha256 = fingerprint.get().asFile.readText().trim()
            check(workspaceSha256.matches(Regex("[0-9a-f]{64}"))) { "Invalid contract behavior fingerprint" }
            val javaFeature = javaLauncher.get().metadata.languageVersion.asInt()
            reports.junitXml.outputLocation.get().asFile.listFiles().orEmpty()
                .filter { it.isFile && it.name.startsWith("TEST-") && it.extension == "xml" }
                .forEach { report ->
                    val digest = MessageDigest.getInstance("SHA-256").digest(report.readBytes())
                    report.resolveSibling(report.name + ".target.json").writeText(JsonOutput.toJson(mapOf(
                        "schemaVersion" to 1, "target" to fixtureTarget.id, "minecraftVersion" to fixtureTarget.minecraftVersion,
                        "loader" to fixtureTarget.loader, "profile" to fixtureTarget.profile, "testTask" to path,
                        "testJavaFeature" to javaFeature, "workspaceSha256" to workspaceSha256,
                        "reportSha256" to HexFormat.of().formatHex(digest),
                    )) + "\n")
                }
        }
    }
}
