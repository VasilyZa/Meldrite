import java.io.File
import org.gradle.api.Project

/** One Mojmap access definition supplies Loom and Forge's separate compile/runtime formats. */
fun Project.meldriteAccessWidener(loaderAccess: File): File {
    val target = checkNotNull(ownedMeldriteTarget)
    val shared = sharedNativeAccess(target)
    val lines = shared.readLines() + loaderAccess.readLines().filterNot { it.startsWith("accessWidener ") }
    return nativeAccessOutput(target, "meldrite.accesswidener", lines.joinToString("\n") + "\n")
}

fun Project.meldriteForgeAccessTransformer(): File {
    val target = checkNotNull(ownedMeldriteTarget)
    val rules = linkedMapOf<String, Boolean>()
    sharedNativeAccess(target).forEachLine { line ->
        val entry = line.substringBefore('#').trim().split(Regex("\\s+"))
        if (entry[0].isEmpty() || entry[0] == "accessWidener") return@forEachLine
        val access = entry[0].removePrefix("transitive-")
        require(access in setOf("accessible", "extendable", "mutable")) { "Unknown native access rule $line" }
        val owner = entry[2].replace('/', '.')
        val member = when (entry[1]) {
            "class" -> owner
            "field" -> "$owner ${entry[3]}"
            "method" -> "$owner ${entry[3]}${entry[4]}"
            else -> error("Unknown native access member $line")
        }
        rules[member] = rules[member] == true || access != "accessible"
    }
    val text = buildString {
        appendLine("# Generated from the shared Mojmap access widener. Edit the source definition.")
        rules.forEach { (member, removeFinal) ->
            appendLine("${if (removeFinal) "public-f" else "public"} $member")
        }
    }
    return nativeAccessOutput(target, "META-INF/accesstransformer.cfg", text)
}

private fun Project.sharedNativeAccess(target: MeldriteTarget): File {
    val directory = checkNotNull(target.sharedNativeDirectory) { "No shared native sources for ${target.id}" }
    return rootProject.file("$directory/access/meldrite.accesswidener").also {
        require(it.isFile && it.readLines().first() == "accessWidener v2 named") {
            "Missing Mojmap native access definition for ${target.id} ($it)"
        }
    }
}

// Mavenizer reads ATs during configuration, before a task dependency can prepare them.
private fun Project.nativeAccessOutput(target: MeldriteTarget, name: String, contents: String): File {
    // Gradle excludes .gradle from file-system watching. Generated compilation and packaging
    // inputs belong in build/, where changed access rules invalidate incremental consumers.
    val output = rootProject.layout.buildDirectory.file("generated/meldrite/native-access/${target.id}/$name").get().asFile
    synchronized(rootProject) {
        if (!output.isFile || output.readText() != contents) {
            output.parentFile.mkdirs()
            output.writeText(contents)
        }
    }
    return output
}
